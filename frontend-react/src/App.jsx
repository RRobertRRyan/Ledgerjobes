import { useCallback, useEffect, useRef, useState } from 'react';
import Header from './components/Header.jsx';
import Sidebar from './components/Sidebar.jsx';
import MetricCards from './components/MetricCards.jsx';
import FileUploader from './components/FileUploader.jsx';
import InvoicePreview from './components/InvoicePreview.jsx';
import InvoiceTable from './components/InvoiceTable.jsx';
import ModalConfirmacao from './components/ModalConfirmacao.jsx';
import { api } from './services/api.js';
import { exportarNotasExcel } from './services/exportService.js';
import {
  STATUS,
  abreviarChave,
  formatarCnpj,
  formatarMoeda,
  notaParaRascunho,
  rascunhoParaPayload,
} from './utils/fiscal.js';

const TAMANHO_PAGINA = 10;

function useDebounce(valor, atraso = 350) {
  const [debounced, setDebounced] = useState(valor);
  useEffect(() => {
    const t = setTimeout(() => setDebounced(valor), atraso);
    return () => clearTimeout(t);
  }, [valor, atraso]);
  return debounced;
}

export default function App() {
  // Indicadores
  const [resumo, setResumo] = useState(null);
  const [online, setOnline] = useState(null);
  const [atualizadoEm, setAtualizadoEm] = useState(null);

  // Layout
  const [menuAberto, setMenuAberto] = useState(() => window.innerWidth > 900);

  // Listagem / pesquisa
  const [pagina, setPagina] = useState(null);
  const [carregando, setCarregando] = useState(true);
  const [erroLista, setErroLista] = useState('');
  const [termo, setTermo] = useState('');
  const [status, setStatus] = useState('');
  const [dataInicio, setDataInicio] = useState('');
  const [dataFim, setDataFim] = useState('');

  // Exportação
  const [incluirItens, setIncluirItens] = useState(true);
  const [exportando, setExportando] = useState(false);
  const [numPagina, setNumPagina] = useState(0);
  const [versaoLista, setVersaoLista] = useState(0);
  const termoPesquisa = useDebounce(termo);

  // Nota em foco (lida do arquivo, nova ou visualizada)
  const [rascunho, setRascunho] = useState(null);
  const [editavel, setEditavel] = useState(false);
  const [chavePreview, setChavePreview] = useState(0);
  const [processandoArquivo, setProcessandoArquivo] = useState(false);
  const [recentes, setRecentes] = useState([]);

  // Modal e feedback
  const [modal, setModal] = useState(null); // { tipo: 'salvar' } | { tipo: 'excluir', nota }
  const [processandoModal, setProcessandoModal] = useState(false);
  const [toasts, setToasts] = useState([]);
  const proximoToast = useRef(0);

  const notificar = useCallback((mensagem, tipo = 'info') => {
    const id = ++proximoToast.current;
    setToasts((atual) => [...atual, { id, mensagem, tipo }]);
    setTimeout(() => setToasts((atual) => atual.filter((t) => t.id !== id)), 5000);
  }, []);

  const carregarResumo = useCallback(async () => {
    try {
      setResumo(await api.resumo());
      setOnline(true);
      setAtualizadoEm(new Date());
    } catch {
      setOnline(false);
    }
  }, []);

  const recarregar = useCallback(() => {
    setVersaoLista((v) => v + 1);
    carregarResumo();
  }, [carregarResumo]);

  useEffect(() => {
    carregarResumo();
  }, [carregarResumo]);

  // Volta à primeira página quando os filtros mudam.
  useEffect(() => {
    setNumPagina(0);
  }, [termoPesquisa, status, dataInicio, dataFim]);

  useEffect(() => {
    let cancelado = false;
    setCarregando(true);
    api
      .pesquisar({ termo: termoPesquisa, status, dataInicio, dataFim, pagina: numPagina, tamanho: TAMANHO_PAGINA })
      .then((dados) => {
        if (cancelado) return;
        setPagina(dados);
        setErroLista('');
        setOnline(true);
      })
      .catch((erro) => {
        if (cancelado) return;
        setErroLista(erro.message);
        setOnline(false);
      })
      .finally(() => !cancelado && setCarregando(false));
    return () => {
      cancelado = true;
    };
  }, [termoPesquisa, status, dataInicio, dataFim, numPagina, versaoLista]);

  const abrirRascunho = (nota, podeEditar) => {
    setRascunho(notaParaRascunho(nota));
    setEditavel(podeEditar);
    setChavePreview((k) => k + 1); // remonta o preview, limpando o estado de validação
  };

  // ---------- Upload ----------
  const aoReceberArquivo = async (arquivo) => {
    setProcessandoArquivo(true);
    try {
      const nota = await api.processarArquivo(arquivo);
      abrirRascunho(nota, true);
      setRecentes((r) => [{ chave: `${Date.now()}-${arquivo.name}`, nome: arquivo.name, status: nota.status }, ...r].slice(0, 4));
      const mensagens = {
        PENDENTE: ['Nota lida e validada. Confira os dados e salve.', 'success'],
        DUPLICADA: ['Esta nota já está cadastrada no sistema.', 'error'],
        REVISAO_HUMANA: ['Leitura concluída com pendências: revise os campos destacados.', 'info'],
      };
      const [mensagem, tipo] = mensagens[nota.status] ?? ['Arquivo processado.', 'info'];
      notificar(mensagem, tipo);
    } catch (erro) {
      setRecentes((r) => [{ chave: `${Date.now()}-${arquivo.name}`, nome: arquivo.name, status: 'FALHA' }, ...r].slice(0, 4));
      notificar(erro.message, 'error');
    } finally {
      setProcessandoArquivo(false);
    }
  };

  // ---------- CRUD ----------
  const aoNovaNota = () => {
    abrirRascunho({ itens: [{ descricao: '', quantidade: '1', valorUnitario: '', valorTotal: '' }] }, true);
    document.getElementById('preview-titulo')?.scrollIntoView({ behavior: 'smooth', block: 'center' });
  };

  const aoVisualizar = async (nota) => {
    try {
      abrirRascunho(await api.buscar(nota.id), false);
      document.getElementById('preview-titulo')?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    } catch (erro) {
      notificar(erro.message, 'error');
    }
  };

  const fecharModal = useCallback(() => setModal(null), []);

  // ---------- Exportação .xlsx ----------
  const aoExportar = async () => {
    if (dataInicio && dataFim && dataInicio > dataFim) {
      notificar('A data inicial não pode ser posterior à data final.', 'error');
      return;
    }
    setExportando(true);
    try {
      // Usa os filtros aplicados na tabela (o termo sem esperar o debounce).
      const resultado = await exportarNotasExcel({ termo, status, dataInicio, dataFim, incluirItens });
      if (resultado.vazio) {
        notificar('Nenhuma nota encontrada com os filtros atuais: nada para exportar.', 'info');
      } else {
        notificar(`${resultado.total} nota(s) exportada(s) em ${resultado.nomeArquivo}.`, 'success');
      }
    } catch (erro) {
      const prefixo = { 403: 'Acesso negado: ', 413: 'Limite excedido: ' }[erro.status] ?? '';
      notificar(prefixo + erro.message, 'error');
    } finally {
      setExportando(false);
    }
  };

  const confirmarSalvar = async () => {
    setProcessandoModal(true);
    try {
      const payload = rascunhoParaPayload(rascunho);
      const salva = rascunho.id ? await api.atualizar(rascunho.id, payload) : await api.salvar(payload);
      abrirRascunho(salva, false);
      notificar(rascunho.id ? 'Alterações salvas com sucesso.' : 'Nota fiscal salva e aprovada.', 'success');
      recarregar();
    } catch (erro) {
      notificar(erro.message, 'error');
    } finally {
      setProcessandoModal(false);
      setModal(null);
    }
  };

  const confirmarExcluir = async () => {
    const nota = modal.nota;
    setProcessandoModal(true);
    try {
      await api.excluir(nota.id);
      if (rascunho?.id === nota.id) setRascunho(null);
      // Se era o último item da página, volta uma página.
      if ((pagina?.content?.length ?? 0) <= 1 && numPagina > 0) setNumPagina((n) => n - 1);
      notificar('Nota fiscal excluída.', 'success');
      recarregar();
    } catch (erro) {
      notificar(erro.message, 'error');
    } finally {
      setProcessandoModal(false);
      setModal(null);
    }
  };

  const irParaInicio = () => {
    if (window.innerWidth <= 900) setMenuAberto(false);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  const fecharPreview = () => {
    if (rascunho?.id && editavel) {
      // Cancelar edição: recarrega a versão salva.
      aoVisualizar(rascunho);
    } else {
      setRascunho(null);
    }
  };

  return (
    <div className={`app-shell${menuAberto ? '' : ' sidebar-collapsed'}`}>
      <Sidebar onInicio={irParaInicio} onFechar={() => setMenuAberto(false)} />

      <div className="app-content">
      <Header
        online={online}
        atualizadoEm={atualizadoEm}
        onMenu={() => setMenuAberto((aberto) => !aberto)}
        onAtualizar={recarregar}
      />

      <main className="app-main">
        <MetricCards resumo={resumo} />

        <div className="workspace">
          <FileUploader onArquivo={aoReceberArquivo} processando={processandoArquivo} recentes={recentes} />
          <InvoicePreview
            key={chavePreview}
            rascunho={rascunho}
            editavel={editavel}
            salvando={processandoModal && modal?.tipo === 'salvar'}
            onChange={setRascunho}
            onSalvar={() => setModal({ tipo: 'salvar' })}
            onEditar={() => setEditavel(true)}
            onFechar={fecharPreview}
          />
        </div>

        <InvoiceTable
          pagina={pagina}
          carregando={carregando}
          erro={erroLista}
          termo={termo}
          status={status}
          selecionadoId={rascunho?.id}
          onTermo={setTermo}
          onStatus={setStatus}
          dataInicio={dataInicio}
          dataFim={dataFim}
          onDataInicio={setDataInicio}
          onDataFim={setDataFim}
          incluirItens={incluirItens}
          onIncluirItens={setIncluirItens}
          exportando={exportando}
          onExportar={aoExportar}
          onPagina={setNumPagina}
          onNova={aoNovaNota}
          onVisualizar={aoVisualizar}
          onExcluir={(nota) => setModal({ tipo: 'excluir', nota })}
        />
      </main>
      </div>

      <ModalConfirmacao
        aberto={modal?.tipo === 'salvar'}
        titulo={rascunho?.id ? 'Salvar alterações?' : 'Salvar nota fiscal?'}
        mensagem="A nota passou nas validações fiscais e será registrada como Aprovada."
        detalhe={
          rascunho && (
            <>
              <strong>{rascunho.fornecedor}</strong> · {formatarCnpj(rascunho.cnpjEmitente)}
              <br />
              {formatarMoeda(rascunho.valorTotal)} · {rascunho.itens.length} item(ns)
            </>
          )
        }
        textoConfirmar="Salvar"
        processando={processandoModal}
        onConfirmar={confirmarSalvar}
        onCancelar={fecharModal}
      />

      <ModalConfirmacao
        aberto={modal?.tipo === 'excluir'}
        variante="perigo"
        titulo="Excluir nota fiscal?"
        mensagem="Esta ação não pode ser desfeita. A nota e todos os seus itens serão removidos."
        detalhe={
          modal?.nota && (
            <>
              <strong>{modal.nota.fornecedor || 'Sem fornecedor'}</strong> · {STATUS[modal.nota.status]}
              <br />
              Chave {abreviarChave(modal.nota.chaveAcesso)} · {formatarMoeda(modal.nota.valorTotal)}
            </>
          )
        }
        textoConfirmar="Excluir"
        processando={processandoModal}
        onConfirmar={confirmarExcluir}
        onCancelar={fecharModal}
      />

      <div className="toasts" aria-live="polite">
        {toasts.map((t) => (
          <div key={t.id} className={`toast ${t.tipo}`} role={t.tipo === 'error' ? 'alert' : 'status'}>
            <p>{t.mensagem}</p>
            <button type="button" aria-label="Fechar aviso" onClick={() => setToasts((a) => a.filter((x) => x.id !== t.id))}>
              ×
            </button>
          </div>
        ))}
      </div>
    </div>
  );
}
