export default function Sidebar({ onInicio, onFechar }) {
  return (
    <>
      <aside className="sidebar" aria-label="Menu principal">
        <div className="sidebar-logo">
          <img src="/logo-transjobes.png" alt="Transjobes — Rodovias e Ferrovias" width="226" height="104" />
        </div>

        <nav>
          <div className="nav-section">
            <div className="nav-section-title">Painel</div>
            <button type="button" className="nav-item active" aria-current="page" onClick={onInicio}>
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                <path d="M14 3H6a1 1 0 0 0-1 1v16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V8z" />
                <path d="M14 3v5h5M9 13h6M9 17h6" />
              </svg>
              Notas Fiscais
            </button>
          </div>
        </nav>

        <div className="sidebar-footer">ERP Transjobes · Leitor de Notas v1.0</div>
      </aside>
      <div className="sidebar-backdrop" onClick={onFechar} aria-hidden="true" />
    </>
  );
}
