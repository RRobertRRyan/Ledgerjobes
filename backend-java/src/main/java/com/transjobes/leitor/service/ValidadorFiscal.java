package com.transjobes.leitor.service;

import com.transjobes.leitor.exception.NotaInvalidaException;
import com.transjobes.leitor.model.ItemNota;
import com.transjobes.leitor.model.NotaFiscal;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ValidadorFiscal {
    public boolean chaveAcessoValida(String chave) {
        if (chave == null || !chave.matches("\\d{44}")) {
            return false;
        }
        int soma = 0;
        int peso = 2;
        for (int indice = 42; indice >= 0; indice--) {
            soma += Character.digit(chave.charAt(indice), 10) * peso;
            peso = peso == 9 ? 2 : peso + 1;
        }
        int resto = soma % 11;
        int digito = 11 - resto;
        if (digito >= 10) {
            digito = 0;
        }
        return digito == Character.digit(chave.charAt(43), 10);
    }

    public void validar(NotaFiscal nota) {
        if (nota.getChaveAcesso() == null || !chaveAcessoValida(nota.getChaveAcesso())) {
            throw new NotaInvalidaException("A chave de acesso deve ter 44 dígitos e dígito verificador válido.");
        }
        if (nota.getCnpjEmitente() == null || !nota.getCnpjEmitente().matches("\\d{14}")) {
            throw new NotaInvalidaException("O CNPJ do emitente deve conter 14 dígitos numéricos.");
        }
        if (nota.getFornecedor() == null || nota.getFornecedor().isBlank()) {
            throw new NotaInvalidaException("Informe o nome do fornecedor.");
        }
        if (nota.getDataEmissao() == null) {
            throw new NotaInvalidaException("Informe a data de emissão.");
        }
        if (nota.getValorTotal() == null || nota.getValorTotal().signum() < 0) {
            throw new NotaInvalidaException("O valor total deve ser informado e não pode ser negativo.");
        }

        List<ItemNota> itens = nota.getItens();
        if (itens == null || itens.isEmpty()) {
            throw new NotaInvalidaException("A nota deve possuir ao menos um item.");
        }
        BigDecimal soma = BigDecimal.ZERO;
        for (ItemNota item : itens) {
            if (item.getDescricao() == null || item.getDescricao().isBlank()
                    || item.getValorTotal() == null || item.getValorTotal().signum() < 0) {
                throw new NotaInvalidaException("Cada item precisa de descrição e valor total não negativo.");
            }
            if (item.getQuantidade() != null && item.getValorUnitario() != null) {
                BigDecimal calculado = item.getQuantidade().multiply(item.getValorUnitario())
                        .setScale(2, java.math.RoundingMode.HALF_UP);
                if (calculado.compareTo(item.getValorTotal()) != 0) {
                    throw new NotaInvalidaException("O valor do item \"" + item.getDescricao()
                            + "\" não corresponde à quantidade multiplicada pelo valor unitário.");
                }
            }
            soma = soma.add(item.getValorTotal());
        }
        if (soma.compareTo(nota.getValorTotal()) != 0) {
            throw new NotaInvalidaException("A soma dos itens (" + soma.toPlainString()
                    + ") não corresponde ao valor total da nota (" + nota.getValorTotal().toPlainString() + ").");
        }
    }
}
