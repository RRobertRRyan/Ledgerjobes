export default function Header({ online, atualizadoEm, onMenu, onAtualizar }) {
  const statusTexto = online === null ? 'Conectando…' : online ? 'Servidor online' : 'Servidor offline';
  const statusClasse = online === null ? '' : online ? 'online' : 'offline';
  const hora = atualizadoEm?.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' });

  return (
    <header className="topbar">
      <div className="topbar-left">
        <button type="button" className="icon-btn" onClick={onMenu} aria-label="Abrir ou fechar o menu">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round">
            <path d="M4 7h16M4 12h16M4 17h16" />
          </svg>
        </button>
        <h1 className="topbar-title">Leitor de Notas Fiscais</h1>
      </div>

      <div className="topbar-right">
        {hora && (
          <span className="updated-at">
            Atualizado às {hora}
            <button type="button" className="icon-btn" onClick={onAtualizar} aria-label="Atualizar dados" style={{ width: 30, height: 30 }}>
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                <path d="M21 12a9 9 0 1 1-2.64-6.36L21 8" /><path d="M21 3v5h-5" />
              </svg>
            </button>
          </span>
        )}
        <span className="server-chip" role="status">
          <span className={`status-dot ${statusClasse}`} />
          <span>{statusTexto}</span>
        </span>
      </div>
    </header>
  );
}
