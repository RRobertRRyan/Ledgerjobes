import { useEffect, useRef } from 'react';

/**
 * Modal genérico de confirmação.
 * variante: 'perigo' (exclusão) ou 'primario' (salvamento).
 */
export default function ModalConfirmacao({
  aberto,
  titulo,
  mensagem,
  detalhe,
  textoConfirmar = 'Confirmar',
  textoCancelar = 'Cancelar',
  variante = 'primario',
  processando = false,
  onConfirmar,
  onCancelar,
}) {
  const cancelarRef = useRef(null);

  useEffect(() => {
    if (!aberto) return undefined;
    // Foco no botão "Cancelar": a ação segura é a padrão.
    cancelarRef.current?.focus();
    const aoTeclar = (e) => {
      if (e.key === 'Escape' && !processando) onCancelar();
    };
    document.addEventListener('keydown', aoTeclar);
    return () => document.removeEventListener('keydown', aoTeclar);
  }, [aberto, processando, onCancelar]);

  if (!aberto) return null;
  const perigo = variante === 'perigo';

  return (
    <div
      className="modal-backdrop"
      onMouseDown={(e) => e.target === e.currentTarget && !processando && onCancelar()}
    >
      <div className="modal" role="alertdialog" aria-modal="true" aria-labelledby="modal-titulo" aria-describedby="modal-msg">
        <div className={`modal-icon${perigo ? ' danger' : ''}`} aria-hidden="true">
          {perigo ? (
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
              <path d="M3 6h18M8 6V4h8v2M19 6l-1 14H6L5 6M10 11v6M14 11v6" />
            </svg>
          ) : (
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
              <path d="M20 6 9 17l-5-5" />
            </svg>
          )}
        </div>
        <h2 id="modal-titulo" className="modal-title">{titulo}</h2>
        <p id="modal-msg" className="modal-message">{mensagem}</p>
        {detalhe && <div className="modal-detail">{detalhe}</div>}
        <div className="modal-actions">
          <button ref={cancelarRef} type="button" className="btn btn-outline" onClick={onCancelar} disabled={processando}>
            {textoCancelar}
          </button>
          <button
            type="button"
            className={`btn ${perigo ? 'btn-danger' : 'btn-dark'}`}
            onClick={onConfirmar}
            disabled={processando}
          >
            {processando ? 'Aguarde…' : textoConfirmar}
          </button>
        </div>
      </div>
    </div>
  );
}
