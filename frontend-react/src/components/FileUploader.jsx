import { useRef, useState } from 'react';
import { STATUS } from '../utils/fiscal.js';

const EXTENSOES = ['xml', 'pdf', 'png', 'jpg', 'jpeg', 'webp', 'tif', 'tiff'];
const TAMANHO_MAXIMO = 15 * 1024 * 1024; // mesmo limite do backend

export default function FileUploader({ onArquivo, processando, recentes }) {
  const inputRef = useRef(null);
  const [arrastando, setArrastando] = useState(false);
  const [erro, setErro] = useState('');

  const validar = (arquivo) => {
    const extensao = arquivo.name.split('.').pop()?.toLowerCase();
    if (!EXTENSOES.includes(extensao)) return 'Formato não suportado. Envie XML, PDF ou imagem.';
    if (arquivo.size === 0) return 'O arquivo está vazio.';
    if (arquivo.size > TAMANHO_MAXIMO) return 'O arquivo excede o limite de 15 MB.';
    return '';
  };

  const receber = (lista) => {
    const arquivo = lista?.[0];
    if (!arquivo || processando) return;
    const mensagem = validar(arquivo);
    setErro(mensagem);
    if (!mensagem) onArquivo(arquivo);
  };

  const abrirSeletor = () => !processando && inputRef.current?.click();

  return (
    <section id="enviar" className="card" aria-labelledby="upload-titulo">
      <div className="card-header">
        <div>
          <h2 id="upload-titulo" className="card-title">Enviar nota fiscal</h2>
          <div className="card-subtitle">A leitura é feita automaticamente ao soltar o arquivo.</div>
        </div>
      </div>

      <div
        className={`dropzone${arrastando ? ' is-dragging' : ''}${processando ? ' is-busy' : ''}`}
        role="button"
        tabIndex={0}
        aria-busy={processando}
        aria-label="Área para soltar ou selecionar o arquivo da nota fiscal"
        onClick={abrirSeletor}
        onKeyDown={(e) => (e.key === 'Enter' || e.key === ' ') && (e.preventDefault(), abrirSeletor())}
        onDragOver={(e) => {
          e.preventDefault();
          setArrastando(true);
        }}
        onDragLeave={() => setArrastando(false)}
        onDrop={(e) => {
          e.preventDefault();
          setArrastando(false);
          receber(e.dataTransfer.files);
        }}
      >
        <div className="dropzone-icon" aria-hidden="true">
          <svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M12 16V4M7 9l5-5 5 5" />
            <path d="M20 16v3a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1v-3" />
          </svg>
        </div>
        <div className="dropzone-title">
          {processando ? 'Lendo a nota fiscal…' : arrastando ? 'Solte o arquivo aqui' : 'Arraste e solte a nota fiscal'}
        </div>
        <div className="dropzone-hint">ou clique para selecionar · até 15 MB</div>
        <button type="button" className="btn btn-primary" disabled={processando} tabIndex={-1}>
          Selecionar arquivo
        </button>
        <div className="file-types" aria-hidden="true">
          <span className="file-type">XML</span>
          <span className="file-type">PDF</span>
          <span className="file-type">JPG</span>
          <span className="file-type">PNG</span>
        </div>
        <input
          ref={inputRef}
          type="file"
          hidden
          accept={EXTENSOES.map((e) => `.${e}`).join(',')}
          onChange={(e) => {
            receber(e.target.files);
            e.target.value = '';
          }}
        />
      </div>

      {processando && (
        <div className="upload-progress" aria-hidden="true">
          <span />
        </div>
      )}

      {erro && (
        <div className="alert alert-warning" role="alert" style={{ marginTop: 14 }}>
          {erro}
        </div>
      )}

      {recentes.length > 0 && (
        <>
          <div className="section-title">Leituras recentes</div>
          <ul className="recent-uploads">
            {recentes.map((r) => (
              <li key={r.chave}>
                <span className="file-name" title={r.nome}>{r.nome}</span>
                <span className={`badge badge-${r.status}`}>{STATUS[r.status] ?? r.status}</span>
              </li>
            ))}
          </ul>
        </>
      )}
    </section>
  );
}
