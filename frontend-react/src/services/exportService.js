import { BASE_URL, cabecalhosSessao } from './api.js';

const MENSAGENS_PADRAO = {
  400: 'Filtros inválidos. Confira o status e as datas.',
  403: 'Seu perfil não tem permissão para gerar relatórios financeiros.',
  413: 'A exportação passa do limite de linhas. Refine os filtros (ex.: um período menor).',
};

/** Erro de exportação com o código HTTP, para a tela escolher a mensagem/visual. */
export class ErroExportacao extends Error {
  constructor(mensagem, status) {
    super(mensagem);
    this.status = status;
  }
}

function nomeDoArquivo(contentDisposition) {
  const encontrado = /filename\*?=(?:UTF-8'')?"?([^";]+)"?/i.exec(contentDisposition ?? '');
  return encontrado ? decodeURIComponent(encontrado[1]) : 'notas-fiscais.xlsx';
}

function baixar(blob, nome) {
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = nome;
  document.body.appendChild(link);
  link.click();
  link.remove();
  // Dá tempo ao navegador de iniciar o download antes de liberar a memória.
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

/**
 * Exporta as notas para .xlsx com os mesmos filtros da tabela e inicia o download.
 * Retorna { vazio: true } quando nenhuma nota atende aos filtros,
 * ou { total, nomeArquivo } em caso de sucesso. Lança ErroExportacao nos demais casos.
 */
export async function exportarNotasExcel({ termo = '', status = '', dataInicio = '', dataFim = '', incluirItens = false } = {}) {
  const params = new URLSearchParams({ incluirItens: String(incluirItens) });
  if (termo.trim()) params.set('busca', termo.trim());
  if (status) params.set('status', status);
  if (dataInicio) params.set('dataInicio', dataInicio);
  if (dataFim) params.set('dataFim', dataFim);

  let resposta;
  try {
    resposta = await fetch(`${BASE_URL}/notas/exportar?${params}`, { headers: cabecalhosSessao() });
  } catch {
    throw new ErroExportacao('Não foi possível conectar ao servidor.', 0);
  }

  if (resposta.status === 204) return { vazio: true };

  if (!resposta.ok) {
    let mensagem = '';
    try {
      // Os erros chegam como JSON { erro: "..." }, mesmo pedindo um arquivo.
      mensagem = (await resposta.json())?.erro ?? '';
    } catch {
      /* corpo não era JSON */
    }
    throw new ErroExportacao(
      mensagem || MENSAGENS_PADRAO[resposta.status] || `Erro ${resposta.status} ao exportar.`,
      resposta.status,
    );
  }

  const blob = await resposta.blob();
  const nomeArquivo = nomeDoArquivo(resposta.headers.get('Content-Disposition'));
  baixar(blob, nomeArquivo);
  return { total: Number(resposta.headers.get('X-Total-Registros') ?? 0), nomeArquivo };
}
