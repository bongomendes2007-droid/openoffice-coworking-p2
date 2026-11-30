package br.com.openoffice.util;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Cores do sistema a partir de duas cores da marca do cliente (primária e destaque).
 * Os tons mais claros e mais escuros são calculados aqui, então basta configurar as duas.
 */
public final class Tema {

    private static final Pattern HEX = Pattern.compile("#?[0-9a-fA-F]{6}");

    private final int[] primaria;
    private final int[] destaque;

    public Tema(String corPrimaria, String corDestaque) {
        this.primaria = rgb(corPrimaria, new int[]{0x1f, 0x6f, 0x5c});
        this.destaque = rgb(corDestaque, new int[]{0xc9, 0x8a, 0x1b});
    }

    /** Lê "#RRGGBB" (ou "RRGGBB"); se vier inválida, usa a cor padrão. */
    static int[] rgb(String hex, int[] padrao) {
        if (hex == null || !HEX.matcher(hex.trim()).matches()) {
            return padrao;
        }
        String h = hex.trim().replace("#", "");
        return new int[]{Integer.parseInt(h.substring(0, 2), 16), Integer.parseInt(h.substring(2, 4), 16),
                Integer.parseInt(h.substring(4, 6), 16)};
    }

    /** Mistura a cor com outra (peso = quanto da outra entra, de 0 a 1). */
    static int[] misturar(int[] cor, int[] outra, double peso) {
        int[] r = new int[3];
        for (int i = 0; i < 3; i++) {
            r[i] = (int) Math.round(cor[i] * (1 - peso) + outra[i] * peso);
        }
        return r;
    }

    static String hex(int[] c) {
        return String.format(Locale.ROOT, "#%02x%02x%02x", c[0], c[1], c[2]);
    }

    /** Luminância relativa (WCAG), para decidir se o texto por cima deve ser claro ou escuro. */
    static double luminancia(int[] c) {
        double[] v = new double[3];
        for (int i = 0; i < 3; i++) {
            double s = c[i] / 255.0;
            v[i] = s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
    }

    private static final int[] BRANCO = {255, 255, 255};
    private static final int[] PRETO = {0, 0, 0};

    private static String textoSobre(int[] fundo) {
        return luminancia(fundo) > 0.45 ? "#14110a" : "#ffffff";
    }

    // ----- Painel (fundo claro) -----
    public String getPrimaria() { return hex(primaria); }
    public String getPrimariaEscura() { return hex(misturar(primaria, PRETO, 0.22)); }
    public String getPrimariaClara() { return hex(misturar(primaria, BRANCO, 0.86)); }
    public String getPrimariaRgb() { return primaria[0] + ", " + primaria[1] + ", " + primaria[2]; }
    public String getTextoSobrePrimaria() { return textoSobre(primaria); }
    public String getFundoPainel() { return hex(misturar(primaria, BRANCO, 0.955)); }
    public String getLinhaPainel() { return hex(misturar(primaria, BRANCO, 0.86)); }
    public String getDestaque() { return hex(destaque); }
    public String getDestaqueClaro() { return hex(misturar(destaque, BRANCO, 0.82)); }
    public String getTextoSobreDestaque() { return textoSobre(destaque); }

    // ----- Site de reservas (fundo escuro) -----
    public String getSiteFundo() { return hex(misturar(primaria, PRETO, 0.55)); }
    public String getSiteFundo2() { return hex(misturar(primaria, PRETO, 0.35)); }
    public String getSiteCartao() { return hex(misturar(primaria, PRETO, 0.18)); }
    public String getSiteLinha() { return hex(misturar(primaria, BRANCO, 0.16)); }
    public String getSiteSuave() { return hex(misturar(primaria, BRANCO, 0.62)); }
    public String getSiteLaje() { return hex(misturar(primaria, PRETO, 0.25)); }
    public String getSiteCorredor() { return hex(misturar(primaria, BRANCO, 0.08)); }
}
