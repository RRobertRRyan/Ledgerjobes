package com.transjobes.leitor.service;

import java.nio.charset.StandardCharsets;

/** Identifica o tipo real do arquivo pelos primeiros bytes ("magic numbers"). */
final class AssinaturaArquivo {
    private AssinaturaArquivo() {
    }

    /** Devolve o MIME detectado ou {@code null} se não for XML, PDF ou imagem suportada. */
    static String detectar(byte[] b) {
        if (b == null || b.length < 4) {
            return null;
        }
        if (comeca(b, 0, 0x25, 0x50, 0x44, 0x46, 0x2D)) { // %PDF-
            return "application/pdf";
        }
        if (comeca(b, 0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return "image/png";
        }
        if (comeca(b, 0, 0xFF, 0xD8, 0xFF)) {
            return "image/jpeg";
        }
        if (b.length >= 12 && comeca(b, 0, 'R', 'I', 'F', 'F') && comeca(b, 8, 'W', 'E', 'B', 'P')) {
            return "image/webp";
        }
        if (comeca(b, 0, 'I', 'I', 0x2A, 0x00) || comeca(b, 0, 'M', 'M', 0x00, 0x2A)) {
            return "image/tiff";
        }
        int i = comeca(b, 0, 0xEF, 0xBB, 0xBF) ? 3 : 0; // BOM UTF-8
        while (i < b.length && Character.isWhitespace(b[i])) {
            i++;
        }
        if (i < b.length && b[i] == '<') {
            String inicio = new String(b, i, Math.min(256, b.length - i), StandardCharsets.ISO_8859_1).toLowerCase();
            // XML de NF-e; HTML disfarçado de .xml é recusado.
            return inicio.startsWith("<html") || inicio.startsWith("<!doctype html") || inicio.contains("<script")
                    ? null : "application/xml";
        }
        return null;
    }

    private static boolean comeca(byte[] b, int offset, int... esperado) {
        if (b.length < offset + esperado.length) {
            return false;
        }
        for (int i = 0; i < esperado.length; i++) {
            if ((b[offset + i] & 0xFF) != esperado[i]) {
                return false;
            }
        }
        return true;
    }
}
