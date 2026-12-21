import { useMemo, useState } from 'react';
import {
  STATUS,
  centavosParaTexto,
  formatarChave,
  formatarCnpj,
  formatarData,
  formatarMoeda,
  multiplicarCentavos,
  somenteDigitos,
  validarRascunho,
} from '../utils/fiscal.js';

const ITEM_VAZIO = { descricao: '', quantidade: '1', valorUnitario: '', valorTotal: '' };

/**
 * Visualização detalhada da nota.
 * - editavel=false: leitura da nota salva (com botão "Editar").
 * - editavel=true: formulário com validação instantânea (nota lida, nova ou em edição).
 */
export default function InvoicePreview({ rascunho, editavel, salvando, onChange, onSalvar, onEditar, onFechar }) {
  const [tentouSalvar, setTentouSalvar] = useState(false);
  const validacao = useMemo(() => (rascunho ? validarRascunho(rascunho) : null), [rascunho]);

  if (!rascunho) {
    return (
      <section className="card" aria-labelledby="preview-titulo">
        <div className="card-header">
          <div>
            <h2 id="preview-titulo" className="card-title">Prévia da nota</h2>
            <div className="card-subtitle">Os dados extraídos aparecem aqui para conferência.</div>
          </div>
        </div>
        <div className="preview-empty">
          <strong>Nenhuma nota selecionada</strong>
          Envie um arquivo, clique em “Nova nota” ou visualize uma nota da lista.
        </div>
      </section>
    );
  }

  const { erros, itensErros, somaItens, totalCentavos, valido } = validacao;
  const novo = !rascunho.id;

  const atualizar = (campo, valor) => onChange({ ...rascunho, [campo]: valor });

  const atualizarItem = (indice, campo, valor) => {
    const itens = rascunho.itens.map((item, i) => {
      if (i !== indice) return item;
      const novoItem = { ...item, [campo]: valor };
      // Recalcula o total do item quando quantidade e valor unitário são válidos.
      if (campo === 'quantidade' || campo === 'valorUnitario') {
        const calculado = multiplicarCentavos(novoItem.quantidade, novoItem.valorUnitario);
        if (calculado !== null) novoItem.valorTotal = centavosParaTexto(calculado);
      }
      return novoItem;
    });
    onChange({ ...rascunho, itens });
  };

  const adicionarItem = () => onChange({ ...rascunho, itens: [...rascunho.itens, { ...ITEM_VAZIO }] });
  const removerItem = (indice) => onChange({ ...rascunho, itens: rascunho.itens.filter((_, i) => i !== indice) });

  const tentarSalvar = () => {
    setTentouSalvar(true);
    if (valido) onSalvar();
  };

  // Mostra o erro de um campo se ele já foi preenchido ou se o usuário tentou salvar.
  const mostrar = (campo) => (tentouSalvar || String(rascunho[campo] ?? '').trim() !== '') && erros[campo];
  const classeInput = (campo) => {
    if (mostrar(campo)) return 'input is-invalid';
    return String(rascunho[campo] ?? '').trim() !== '' ? 'input is-valid' : 'input';
  };

  const chaveDigitos = somenteDigitos(rascunho.chaveAcesso);
  const somaConfere = somaItens !== null && totalCentavos !== null && somaItens === totalCentavos;

  return (
    <section className="card" aria-labelledby="preview-titulo">
      <div className="card-header">
        <div>
          <h2 id="preview-titulo" className="card-title">
            {novo ? 'Prévia da nota lida' : `Nota fiscal #${rascunho.id}`}
          </h2>
          <div className="card-subtitle">
            {rascunho.arquivoNome ? `Arquivo: ${rascunho.arquivoNome}` : novo ? 'Cadastro manual' : 'Sem arquivo de origem'}
            {rascunho.arquivoSha256 && (
              <span className="hash-ref" title={`SHA-256: ${rascunho.arquivoSha256}`}>
                {' · '}Original guardado · SHA-256 {rascunho.arquivoSha256.slice(0, 12)}…
              </span>
            )}
          </div>
        </div>
        <span className={`badge badge-${rascunho.status}`}>{STATUS[rascunho.status] ?? rascunho.status}</span>
      </div>

      {editavel && rascunho.alertas?.length > 0 && (
        <div className="alerts">
          {rascunho.alertas.map((alerta) => (
            <div key={alerta} className="alert alert-warning">{alerta}</div>
          ))}
        </div>
      )}
      {editavel && valido && (
        <div className="alerts">
          <div className="alert alert-success">Todas as validações fiscais passaram. A nota pode ser salva.</div>
        </div>
      )}

      {editavel ? (
        <div className="form-grid">
          <div className="field span-2">
            <label htmlFor="f-chave">Chave de acesso</label>
            <input
              id="f-chave"
              className={`${classeInput('chaveAcesso')} mono`}
              inputMode="numeric"
              placeholder="44 dígitos"
              value={formatarChave(rascunho.chaveAcesso) === '—' ? '' : formatarChave(rascunho.chaveAcesso)}
              onChange={(e) => atualizar('chaveAcesso', somenteDigitos(e.target.value).slice(0, 44))}
              aria-invalid={Boolean(mostrar('chaveAcesso'))}
              aria-describedby="m-chave"
            />
            <div id="m-chave" className={`field-msg ${mostrar('chaveAcesso') ? 'error' : 'ok'}`}>
              {mostrar('chaveAcesso') || (chaveDigitos.length === 44 ? '✓ Dígito verificador válido (Módulo 11)' : '')}
            </div>
          </div>

          <div className="field">
            <label htmlFor="f-cnpj">CNPJ do emitente</label>
            <input
              id="f-cnpj"
              className={`${classeInput('cnpjEmitente')} mono`}
              inputMode="numeric"
              placeholder="00.000.000/0000-00"
              value={somenteDigitos(rascunho.cnpjEmitente).length === 14 ? formatarCnpj(rascunho.cnpjEmitente) : rascunho.cnpjEmitente}
              onChange={(e) => atualizar('cnpjEmitente', somenteDigitos(e.target.value).slice(0, 14))}
              aria-invalid={Boolean(mostrar('cnpjEmitente'))}
            />
            <div className="field-msg error">{mostrar('cnpjEmitente')}</div>
          </div>

          <div className="field">
            <label htmlFor="f-data">Data de emissão</label>
            <input
              id="f-data"
              type="date"
              className={classeInput('dataEmissao')}
              value={rascunho.dataEmissao}
              onChange={(e) => atualizar('dataEmissao', e.target.value)}
              aria-invalid={Boolean(mostrar('dataEmissao'))}
            />
            <div className="field-msg error">{mostrar('dataEmissao')}</div>
          </div>

          <div className="field">
            <label htmlFor="f-fornecedor">Fornecedor</label>
            <input
              id="f-fornecedor"
              className={classeInput('fornecedor')}
              placeholder="Razão social do emitente"
              value={rascunho.fornecedor}
              onChange={(e) => atualizar('fornecedor', e.target.value)}
              aria-invalid={Boolean(mostrar('fornecedor'))}
            />
            <div className="field-msg error">{mostrar('fornecedor')}</div>
          </div>

          <div className="field">
            <label htmlFor="f-total">Valor total (R$)</label>
            <input
              id="f-total"
              className={`${classeInput('valorTotal')} num`}
              inputMode="decimal"
              placeholder="0,00"
              value={rascunho.valorTotal}
              onChange={(e) => atualizar('valorTotal', e.target.value)}
              aria-invalid={Boolean(mostrar('valorTotal'))}
            />
            <div className="field-msg error">{mostrar('valorTotal')}</div>
          </div>

          <div className="field">
            <label htmlFor="f-job">Job / OS (opcional)</label>
            <input
              id="f-job"
              className="input"
              maxLength={40}
              placeholder="Ex.: OS-2026-0042"
              value={rascunho.jobOs}
              onChange={(e) => atualizar('jobOs', e.target.value)}
            />
          </div>

          <div className="field">
            <span className="label">Evento fiscal (SEFAZ)</span>
            <div className="read-value">{rascunho.eventoFiscal || 'Não informado no arquivo'}</div>
          </div>
        </div>
      ) : (
        <div className="form-grid">
          <div className="field span-2">
            <span className="label">Chave de acesso</span>
            <div className="read-value mono">{formatarChave(rascunho.chaveAcesso)}</div>
          </div>
          <div className="field">
            <span className="label">CNPJ do emitente</span>
            <div className="read-value mono">{formatarCnpj(rascunho.cnpjEmitente)}</div>
          </div>
          <div className="field">
            <span className="label">Data de emissão</span>
            <div className="read-value">{formatarData(rascunho.dataEmissao)}</div>
          </div>
          <div className="field">
            <span className="label">Fornecedor</span>
            <div className="read-value">{rascunho.fornecedor || '—'}</div>
          </div>
          <div className="field">
            <span className="label">Valor total</span>
            <div className="read-value num" style={{ justifyContent: 'flex-end', fontWeight: 700 }}>
              {formatarMoeda(rascunho.valorTotal)}
            </div>
          </div>
          <div className="field">
            <span className="label">Job / OS</span>
            <div className="read-value">{rascunho.jobOs || '—'}</div>
          </div>
          <div className="field">
            <span className="label">Evento fiscal (SEFAZ)</span>
            <div className="read-value">{rascunho.eventoFiscal || 'Não informado no arquivo'}</div>
          </div>
        </div>
      )}

      <div className="section-title">
        <span>Itens ({rascunho.itens.length})</span>
        {editavel && (
          <button type="button" className="btn btn-ghost btn-sm" onClick={adicionarItem}>
            + Adicionar item
          </button>
        )}
      </div>

      <div style={{ overflowX: 'auto' }}>
        <table className="items-table">
          <thead>
            <tr>
              <th className="col-desc">Descrição</th>
              <th className="num">Qtd.</th>
              <th className="num">Valor unit.</th>
              <th className="num">Total</th>
              {editavel && <th aria-label="Ações" />}
            </tr>
          </thead>
          <tbody>
            {rascunho.itens.length === 0 && (
              <tr>
                <td colSpan={editavel ? 5 : 4} className="muted" style={{ textAlign: 'center', padding: 16 }}>
                  Nenhum item. {editavel && 'Use “Adicionar item”.'}
                </td>
              </tr>
            )}
            {rascunho.itens.map((item, i) => {
              const e = (tentouSalvar || item.descricao || item.valorTotal) ? itensErros[i] ?? {} : {};
              return editavel ? (
                <tr key={i}>
                  <td>
                    <input
                      className={`input${e.descricao ? ' is-invalid' : ''}`}
                      value={item.descricao}
                      placeholder="Descrição do produto"
                      aria-label={`Descrição do item ${i + 1}`}
                      onChange={(ev) => atualizarItem(i, 'descricao', ev.target.value)}
                    />
                  </td>
                  <td>
                    <input
                      className={`input num${e.quantidade ? ' is-invalid' : ''}`}
                      inputMode="decimal"
                      value={item.quantidade}
                      aria-label={`Quantidade do item ${i + 1}`}
                      onChange={(ev) => atualizarItem(i, 'quantidade', ev.target.value)}
                    />
                  </td>
                  <td>
                    <input
                      className={`input num${e.valorUnitario ? ' is-invalid' : ''}`}
                      inputMode="decimal"
                      value={item.valorUnitario}
                      placeholder="0,00"
                      aria-label={`Valor unitário do item ${i + 1}`}
                      onChange={(ev) => atualizarItem(i, 'valorUnitario', ev.target.value)}
                    />
                  </td>
                  <td>
                    <input
                      className={`input num${e.valorTotal ? ' is-invalid' : ''}`}
                      inputMode="decimal"
                      value={item.valorTotal}
                      placeholder="0,00"
                      title={e.valorTotal || ''}
                      aria-label={`Valor total do item ${i + 1}`}
                      onChange={(ev) => atualizarItem(i, 'valorTotal', ev.target.value)}
                    />
                    {e.valorTotal && <div className="field-msg error">{e.valorTotal}</div>}
                  </td>
                  <td>
                    <button
                      type="button"
                      className="btn btn-ghost danger btn-sm"
                      onClick={() => removerItem(i)}
                      aria-label={`Remover item ${i + 1}`}
                    >
                      ✕
                    </button>
                  </td>
                </tr>
              ) : (
                <tr key={i}>
                  <td>{item.descricao}</td>
                  <td className="num">{item.quantidade ? Number(item.quantidade).toLocaleString('pt-BR') : '—'}</td>
                  <td className="num">{formatarMoeda(item.valorUnitario)}</td>
                  <td className="num">{formatarMoeda(item.valorTotal)}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>

      <div
        className={`totals-bar ${somaItens === null || totalCentavos === null ? '' : somaConfere ? 'match' : 'mismatch'}`}
        role="status"
      >
        <span>
          Soma dos itens: <strong>{somaItens === null ? '—' : formatarMoeda(somaItens)}</strong>
          {' · '}Total da nota: <strong>{totalCentavos === null ? '—' : formatarMoeda(totalCentavos)}</strong>
        </span>
        {somaConfere && <span className="field-msg ok">✓ Valores conferem</span>}
        {editavel && somaItens !== null && !somaConfere && rascunho.itens.length > 0 && (
          <button
            type="button"
            className="btn btn-outline btn-sm"
            onClick={() => atualizar('valorTotal', centavosParaTexto(somaItens))}
          >
            Usar soma como total
          </button>
        )}
      </div>
      {editavel && (tentouSalvar || somaItens !== null) && erros.itens && !somaConfere && (
        <div className="field-msg error" style={{ marginTop: 6 }}>{erros.itens}</div>
      )}

      <div className="form-actions">
        {editavel ? (
          <>
            <button type="button" className="btn btn-outline" onClick={onFechar} disabled={salvando}>
              {novo ? 'Descartar' : 'Cancelar edição'}
            </button>
            <button type="button" className="btn btn-primary" onClick={tentarSalvar} disabled={salvando}>
              {salvando ? 'Salvando…' : novo ? 'Salvar nota' : 'Salvar alterações'}
            </button>
          </>
        ) : (
          <>
            <button type="button" className="btn btn-outline" onClick={onFechar}>Fechar</button>
            <button type="button" className="btn btn-dark" onClick={onEditar}>Editar</button>
          </>
        )}
      </div>
    </section>
  );
}
