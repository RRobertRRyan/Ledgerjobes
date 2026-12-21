import { STATUS, abreviarChave, formatarCnpj, formatarData, formatarMoeda } from '../utils/fiscal.js';

export default function InvoiceTable({
  pagina,
  carregando,
  erro,
  termo,
  status,
  dataInicio,
  dataFim,
  selecionadoId,
  exportando,
  incluirItens,
  onTermo,
  onStatus,
  onDataInicio,
  onDataFim,
  onIncluirItens,
  onExportar,
  onPagina,
  onNova,
  onVisualizar,
  onExcluir,
}) {
  const notas = pagina?.content ?? [];
  const numero = pagina?.number ?? pagina?.page?.number ?? 0;
  const totalPaginas = pagina?.totalPages ?? pagina?.page?.totalPages ?? 0;
  const totalItens = pagina?.totalElements ?? pagina?.page?.totalElements ?? 0;

  return (
    <section id="notas" className="card" aria-labelledby="tabela-titulo">
      <div className="card-header">
        <div>
          <h2 id="tabela-titulo" className="card-title">Notas fiscais</h2>
          <div className="card-subtitle">Pesquise por chave de acesso, CNPJ ou fornecedor.</div>
        </div>
        <div className="header-actions">
          <button
            type="button"
            className="btn btn-export"
            onClick={onExportar}
            disabled={exportando || carregando}
            aria-busy={exportando}
            title="Exporta as notas com os filtros aplicados abaixo"
          >
            {exportando ? (
              <span className="spinner" aria-hidden="true" />
            ) : (
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                <path d="M12 3v12M7 10l5 5 5-5" />
                <path d="M4 15v4a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-4" />
              </svg>
            )}
            {exportando ? 'Gerando…' : 'Exportar Excel'}
          </button>
          <button type="button" className="btn btn-primary" onClick={onNova}>
            + Nova nota
          </button>
        </div>
      </div>

      <div className="toolbar">
        <div className="search">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
            <circle cx="11" cy="11" r="7" />
            <path d="m20 20-3.5-3.5" />
          </svg>
          <input
            type="search"
            className="input"
            placeholder="Buscar chave, CNPJ ou fornecedor…"
            value={termo}
            onChange={(e) => onTermo(e.target.value)}
            aria-label="Pesquisar notas"
          />
        </div>
        <label className="date-filter">
          <span>De</span>
          <input
            type="date"
            className="input"
            value={dataInicio}
            max={dataFim || undefined}
            onChange={(e) => onDataInicio(e.target.value)}
            aria-label="Data de emissão inicial"
          />
        </label>
        <label className="date-filter">
          <span>Até</span>
          <input
            type="date"
            className="input"
            value={dataFim}
            min={dataInicio || undefined}
            onChange={(e) => onDataFim(e.target.value)}
            aria-label="Data de emissão final"
          />
        </label>
      </div>

      <div className="status-pills" role="group" aria-label="Filtrar por status">
        {[['', 'Todos'], ...Object.entries(STATUS)].map(([valor, rotulo]) => (
          <button
            key={valor || 'todos'}
            type="button"
            className={`pill${status === valor ? ' active' : ''}`}
            aria-pressed={status === valor}
            onClick={() => onStatus(valor)}
          >
            {rotulo}
          </button>
        ))}
      </div>

      <div className="export-bar">
        <label className="checkbox">
          <input type="checkbox" checked={incluirItens} onChange={(e) => onIncluirItens(e.target.checked)} />
          Incluir aba de itens na exportação
        </label>
        <span className="export-note">
          O Excel é só para conferência: o arquivo original (XML/PDF/imagem) continua guardado e é referenciado pelo hash SHA-256.
        </span>
      </div>

      <div className="table-wrap" aria-busy={carregando}>
        <table className="data-table">
          <thead>
            <tr>
              <th>Fornecedor</th>
              <th>CNPJ</th>
              <th>Chave de acesso</th>
              <th>Emissão</th>
              <th className="num">Valor total</th>
              <th>Status</th>
              <th className="num">Ações</th>
            </tr>
          </thead>
          <tbody>
            {erro ? (
              <tr>
                <td colSpan={7} className="table-empty">{erro}</td>
              </tr>
            ) : notas.length === 0 ? (
              <tr>
                <td colSpan={7} className="table-empty">
                  {carregando
                    ? 'Carregando notas…'
                    : termo || status || dataInicio || dataFim
                      ? 'Nenhuma nota encontrada para os filtros aplicados.'
                      : 'Nenhuma nota cadastrada ainda. Envie um arquivo para começar.'}
                </td>
              </tr>
            ) : (
              notas.map((nota) => (
                <tr key={nota.id} className={nota.id === selecionadoId ? 'is-selected' : ''}>
                  <td className="supplier">{nota.fornecedor || '—'}</td>
                  <td className="mono">{formatarCnpj(nota.cnpjEmitente)}</td>
                  <td className="mono" title={nota.chaveAcesso}>{abreviarChave(nota.chaveAcesso)}</td>
                  <td>{formatarData(nota.dataEmissao)}</td>
                  <td className="num">{formatarMoeda(nota.valorTotal)}</td>
                  <td>
                    <span className={`badge badge-${nota.status}`}>{STATUS[nota.status] ?? nota.status}</span>
                  </td>
                  <td>
                    <div className="actions">
                      <button
                        type="button"
                        className="action-icon"
                        onClick={() => onVisualizar(nota)}
                        title="Visualizar / editar"
                        aria-label={`Visualizar nota de ${nota.fornecedor || 'fornecedor não informado'}`}
                      >
                        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                          <path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z" />
                          <path d="m14.5 5.5 3 3" />
                        </svg>
                      </button>
                      <button
                        type="button"
                        className="action-icon danger"
                        onClick={() => onExcluir(nota)}
                        title="Excluir"
                        aria-label={`Excluir nota de ${nota.fornecedor || 'fornecedor não informado'}`}
                      >
                        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                          <path d="M3 6h18M8 6V4h8v2M6 6l1 14h10l1-14M10 11v6M14 11v6" />
                        </svg>
                      </button>
                    </div>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      <div className="pagination">
        <span>
          {totalItens === 0
            ? '0 notas'
            : `${totalItens.toLocaleString('pt-BR')} nota${totalItens === 1 ? '' : 's'} · página ${numero + 1} de ${Math.max(totalPaginas, 1)}`}
        </span>
        <div className="pagination-controls">
          <button
            type="button"
            className="btn btn-outline btn-sm"
            onClick={() => onPagina(numero - 1)}
            disabled={carregando || numero <= 0}
          >
            ‹ Anterior
          </button>
          <button
            type="button"
            className="btn btn-outline btn-sm"
            onClick={() => onPagina(numero + 1)}
            disabled={carregando || numero + 1 >= totalPaginas}
          >
            Próxima ›
          </button>
        </div>
      </div>
    </section>
  );
}
