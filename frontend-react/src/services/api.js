// Cliente HTTP (fetch) para o backend Spring Boot.
export const BASE_URL = (import.meta.env.VITE_API_URL ?? '/api').replace(/\/$/, '');

/**
 * Contexto enviado em toda requisição (empresa, usuário e perfil).
 * Sem login, vem das variáveis VITE_TENANT_ID, VITE_USUARIO_ID e VITE_PERFIL.
 * Quando houver autenticação, troque por dados do usuário logado / token.
 */
export function cabecalhosSessao() {
  return {
    'X-Tenant-Id': import.meta.env.VITE_TENANT_ID ?? 'transjobes',
    'X-Usuario-Id': import.meta.env.VITE_USUARIO_ID ?? 'usuario-local',
    'X-Perfil': import.meta.env.VITE_PERFIL ?? 'FINANCEIRO',
  };
}

async function requisitar(caminho, opcoes = {}) {
  let resposta;
  try {
    resposta = await fetch(`${BASE_URL}${caminho}`, {
      ...opcoes,
      headers: { ...cabecalhosSessao(), ...opcoes.headers },
    });
  } catch {
    throw new Error('Não foi possível conectar ao servidor. Verifique se o backend está em execução.');
  }
  if (resposta.status === 204) return null;
  const tipo = resposta.headers.get('content-type') ?? '';
  const corpo = tipo.includes('application/json') ? await resposta.json() : await resposta.text();
  if (!resposta.ok) {
    const mensagem = (corpo && (corpo.erro || corpo.message)) || `Erro ${resposta.status} ao comunicar com o servidor.`;
    throw new Error(mensagem);
  }
  return corpo;
}

const json = (metodo, dados) => ({
  method: metodo,
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify(dados),
});

export const api = {
  pesquisar: ({ termo = '', status = '', dataInicio = '', dataFim = '', pagina = 0, tamanho = 10 } = {}) => {
    const params = new URLSearchParams({ termo, pagina, tamanho });
    if (status) params.set('status', status);
    if (dataInicio) params.set('dataInicio', dataInicio);
    if (dataFim) params.set('dataFim', dataFim);
    return requisitar(`/notas/pesquisa?${params}`);
  },
  resumo: () => requisitar('/notas/resumo'),
  buscar: (id) => requisitar(`/notas/${id}`),
  salvar: (nota) => requisitar('/notas', json('POST', nota)),
  atualizar: (id, nota) => requisitar(`/notas/${id}`, json('PUT', nota)),
  excluir: (id) => requisitar(`/notas/${id}`, { method: 'DELETE' }),
  processarArquivo: (arquivo) => {
    const form = new FormData();
    form.append('arquivo', arquivo);
    return requisitar('/notas/upload', { method: 'POST', body: form });
  },
};
