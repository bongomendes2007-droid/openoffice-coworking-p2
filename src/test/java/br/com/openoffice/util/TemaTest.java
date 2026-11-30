package br.com.openoffice.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TemaTest {

    @Test
    @DisplayName("Cores da Bright: azul-marinho com texto branco; dourado com texto escuro")
    void coresDaBright() {
        Tema t = new Tema("#072743", "#FFCB2B");
        assertThat(t.getPrimaria()).isEqualTo("#072743");
        assertThat(t.getDestaque()).isEqualTo("#ffcb2b");
        assertThat(t.getTextoSobrePrimaria()).isEqualTo("#ffffff");
        assertThat(t.getTextoSobreDestaque()).isEqualTo("#14110a");
        assertThat(Tema.luminancia(Tema.rgb(t.getSiteFundo(), null)))
                .isLessThan(Tema.luminancia(Tema.rgb(t.getPrimaria(), null)));
        assertThat(Tema.luminancia(Tema.rgb(t.getFundoPainel(), null))).isGreaterThan(0.85);
    }

    @Test
    @DisplayName("Cor inválida no .env cai para a cor padrão, sem quebrar o sistema")
    void corInvalida() {
        Tema t = new Tema("azul", null);
        assertThat(t.getPrimaria()).isEqualTo("#1f6f5c");
        assertThat(t.getDestaque()).isEqualTo("#c98a1b");
    }
}
