import { formatarMoeda } from '../utils/fiscal.js';

const svg = (children) => (
  <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
    {children}
  </svg>
);

const ICONES = {
  total: svg(<><path d="M14 3H6a1 1 0 0 0-1 1v16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V8z" /><path d="M14 3v5h5" /></>),
  processadas: svg(<><circle cx="12" cy="12" r="9" /><path d="m8 12 3 3 5-6" /></>),
  revisao: svg(<><path d="M12 9v4M12 17h.01" /><path d="M10.3 3.9 2.4 18a2 2 0 0 0 1.7 3h15.8a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z" /></>),
  valor: svg(<><path d="M12 2v20M17 5H9.5a3.5 3.5 0 0 0 0 7h5a3.5 3.5 0 0 1 0 7H6" /></>),
};

export default function MetricCards({ resumo }) {
  const carregando = !resumo;
  const total = resumo?.totalNotas ?? 0;
  const processadas = resumo?.processadas ?? 0;
  const percentual = total ? Math.round((processadas / total) * 100) : 0;

  const cards = [
    { icone: ICONES.total, label: 'Total de notas', value: total.toLocaleString('pt-BR'), hint: 'Cadastradas no sistema' },
    {
      icone: ICONES.processadas,
      label: 'Processadas',
      value: processadas.toLocaleString('pt-BR'),
      hint: total ? `${percentual}% aprovadas na validação` : 'Aprovadas na validação',
      positive: total > 0,
    },
    {
      icone: ICONES.revisao,
      label: 'Em revisão',
      value: (resumo?.emRevisao ?? 0).toLocaleString('pt-BR'),
      hint: 'Aguardando conferência humana',
    },
    { icone: ICONES.valor, label: 'Total em R$', value: formatarMoeda(resumo?.valorTotal ?? 0), hint: 'Soma do valor das notas' },
  ];

  return (
    <section className="metrics" aria-label="Indicadores">
      {cards.map((card) => (
        <article key={card.label} className={`metric${carregando ? ' is-loading' : ''}`}>
          <div className="metric-head">
            <span className="metric-icon" aria-hidden="true">{card.icone}</span>
            <span className="metric-label">{card.label}</span>
          </div>
          <div className="metric-value">{carregando ? '—' : card.value}</div>
          <div className={`metric-hint${card.positive ? ' positive' : ''}`}>{card.hint}</div>
        </article>
      ))}
    </section>
  );
}
