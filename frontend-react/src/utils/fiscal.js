// Utilitários de formatação e validação fiscal (espelham as regras do ValidadorFiscal.java).
// Valores monetários são tratados como decimais exatos (BigInt + escala), nunca como float.

export const STATUS = {
  PENDENTE: 'Pendente',
  APROVADA: 'Aprovada',
  REVISAO_HUMANA: 'Em Revisão',
  DUPLICADA: 'Duplicada',
  FALHA: 'Falha',
};

export const somenteDigitos = (valor) => String(valor ?? '').replace(/\D/g, '');

/** Módulo 11 da chave de acesso NF-e (44 dígitos; pesos 2..9 da direita para a esquerda). */
export function chaveAcessoValida(chave) {
  if (!/^\d{44}$/.test(chave ?? '')) return false;
  let soma = 0;
  let peso = 2;
  for (let i = 42; i >= 0; i--) {
    soma += Number(chave[i]) * peso;
    peso = peso === 9 ? 2 : peso + 1;
  }
  const digito = 11 - (soma % 11);
  return (digito >= 10 ? 0 : digito) === Number(chave[43]);
}

// ---------- Decimal exato ----------

/**
 * Converte texto digitado ("1.234,56", "1234.56", "10") para a forma canônica "1234.56".
 * Retorna null se o texto não for um número decimal não negativo.
 */
export function normalizarDecimal(texto) {
  if (texto === null || texto === undefined) return null;
  let s = String(texto).trim().replace(/\s|R\$/g, '');
  if (s === '') return null;
  if (s.includes(',')) s = s.replace(/\./g, '').replace(',', '.');
  return /^\d+(\.\d+)?$/.test(s) ? s : null;
}

function paraEscalado(canonico) {
  const [inteiro, fracao = ''] = canonico.split('.');
  return { valor: BigInt(inteiro + fracao), escala: fracao.length };
}

/** Converte um decimal canônico para centavos (BigInt), arredondando HALF_UP. */
function paraCentavos({ valor, escala }) {
  if (escala <= 2) return valor * 10n ** BigInt(2 - escala);
  const divisor = 10n ** BigInt(escala - 2);
  return (valor + divisor / 2n) / divisor;
}

export function centavos(texto) {
  const c = normalizarDecimal(texto);
  return c === null ? null : paraCentavos(paraEscalado(c));
}

/** quantidade × valor unitário, arredondado a 2 casas (HALF_UP), em centavos. */
export function multiplicarCentavos(quantidade, unitario) {
  const q = normalizarDecimal(quantidade);
  const u = normalizarDecimal(unitario);
  if (q === null || u === null) return null;
  const a = paraEscalado(q);
  const b = paraEscalado(u);
  return paraCentavos({ valor: a.valor * b.valor, escala: a.escala + b.escala });
}

export function centavosParaTexto(c) {
  if (c === null || c === undefined) return '';
  const negativo = c < 0n;
  const abs = negativo ? -c : c;
  const s = abs.toString().padStart(3, '0');
  return `${negativo ? '-' : ''}${s.slice(0, -2)}.${s.slice(-2)}`;
}

// ---------- Formatação ----------

const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });

export function formatarMoeda(valor) {
  if (valor === null || valor === undefined || valor === '') return '—';
  if (typeof valor === 'bigint') return moeda.format(Number(centavosParaTexto(valor)));
  const n = Number(normalizarDecimal(valor) ?? valor);
  return Number.isFinite(n) ? moeda.format(n) : '—';
}

export function formatarCnpj(cnpj) {
  const d = somenteDigitos(cnpj);
  if (d.length !== 14) return cnpj || '—';
  return d.replace(/^(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})$/, '$1.$2.$3/$4-$5');
}

export function formatarChave(chave) {
  const d = somenteDigitos(chave);
  return d ? d.replace(/(\d{4})(?=\d)/g, '$1 ') : '—';
}

export function abreviarChave(chave) {
  const d = somenteDigitos(chave);
  return d.length > 12 ? `${d.slice(0, 6)}…${d.slice(-6)}` : d || '—';
}

export function formatarData(iso) {
  if (!iso) return '—';
  const [ano, mes, dia] = String(iso).slice(0, 10).split('-');
  return dia ? `${dia}/${mes}/${ano}` : iso;
}

// ---------- Validação do formulário ----------

/**
 * Valida o rascunho da nota e devolve { erros, itensErros, somaItens, totalCentavos, valido }.
 * As mensagens reproduzem as do backend para o usuário ver o problema antes de salvar.
 */
export function validarRascunho(rascunho) {
  const erros = {};
  const chave = somenteDigitos(rascunho.chaveAcesso);
  if (chave.length !== 44) erros.chaveAcesso = `A chave deve ter 44 dígitos (${chave.length} informados).`;
  else if (!chaveAcessoValida(chave)) erros.chaveAcesso = 'Dígito verificador inválido (Módulo 11).';

  const cnpj = somenteDigitos(rascunho.cnpjEmitente);
  if (cnpj.length !== 14) erros.cnpjEmitente = 'O CNPJ deve conter 14 dígitos.';

  if (!rascunho.fornecedor?.trim()) erros.fornecedor = 'Informe o fornecedor.';
  if (!rascunho.dataEmissao) erros.dataEmissao = 'Informe a data de emissão.';

  const totalCentavos = centavos(rascunho.valorTotal);
  if (totalCentavos === null) erros.valorTotal = 'Informe um valor válido (ex.: 1.250,90).';

  const itensErros = [];
  let somaItens = 0n;
  let somaValida = true;
  (rascunho.itens ?? []).forEach((item, i) => {
    const e = {};
    if (!item.descricao?.trim()) e.descricao = 'Obrigatório';
    const total = centavos(item.valorTotal);
    if (total === null) {
      e.valorTotal = 'Inválido';
      somaValida = false;
    } else {
      somaItens += total;
    }
    const temQtd = String(item.quantidade ?? '').trim() !== '';
    const temUnit = String(item.valorUnitario ?? '').trim() !== '';
    if (temQtd && normalizarDecimal(item.quantidade) === null) e.quantidade = 'Inválida';
    if (temUnit && normalizarDecimal(item.valorUnitario) === null) e.valorUnitario = 'Inválido';
    if (temQtd && temUnit && total !== null && !e.quantidade && !e.valorUnitario) {
      const calculado = multiplicarCentavos(item.quantidade, item.valorUnitario);
      if (calculado !== total) e.valorTotal = `Qtd × unit. = ${formatarMoeda(calculado)}`;
    }
    if (Object.keys(e).length) itensErros[i] = e;
  });

  if (!rascunho.itens?.length) erros.itens = 'A nota deve possuir ao menos um item.';
  else if (somaValida && totalCentavos !== null && somaItens !== totalCentavos) {
    erros.itens = `A soma dos itens (${formatarMoeda(somaItens)}) não corresponde ao valor total (${formatarMoeda(totalCentavos)}).`;
  }

  const valido = Object.keys(erros).length === 0 && itensErros.filter(Boolean).length === 0;
  return { erros, itensErros, somaItens: somaValida ? somaItens : null, totalCentavos, valido };
}

/** Converte a nota recebida da API em rascunho editável (valores como texto). */
export function notaParaRascunho(nota) {
  const texto = (v) => (v === null || v === undefined ? '' : String(v));
  return {
    id: nota?.id ?? null,
    chaveAcesso: texto(nota?.chaveAcesso),
    cnpjEmitente: texto(nota?.cnpjEmitente),
    fornecedor: texto(nota?.fornecedor),
    dataEmissao: texto(nota?.dataEmissao).slice(0, 10),
    valorTotal: texto(nota?.valorTotal),
    arquivoNome: nota?.arquivoNome ?? null,
    arquivoSha256: nota?.arquivoSha256 ?? null,
    eventoFiscal: nota?.eventoFiscal ?? null,
    jobOs: texto(nota?.jobOs),
    status: nota?.status ?? 'PENDENTE',
    alertas: nota?.alertas ?? [],
    itens: (nota?.itens ?? []).map((item) => ({
      descricao: texto(item.descricao),
      quantidade: texto(item.quantidade),
      valorUnitario: texto(item.valorUnitario),
      valorTotal: texto(item.valorTotal),
    })),
  };
}

/** Converte o rascunho no corpo JSON aceito pelo backend (decimais como texto canônico). */
export function rascunhoParaPayload(r) {
  return {
    chaveAcesso: somenteDigitos(r.chaveAcesso),
    cnpjEmitente: somenteDigitos(r.cnpjEmitente),
    fornecedor: r.fornecedor.trim(),
    dataEmissao: r.dataEmissao,
    valorTotal: normalizarDecimal(r.valorTotal),
    arquivoNome: r.arquivoNome,
    arquivoSha256: r.arquivoSha256,
    jobOs: r.jobOs?.trim() || null,
    itens: r.itens.map((item) => ({
      descricao: item.descricao.trim(),
      quantidade: normalizarDecimal(item.quantidade),
      valorUnitario: normalizarDecimal(item.valorUnitario),
      valorTotal: normalizarDecimal(item.valorTotal),
    })),
  };
}
