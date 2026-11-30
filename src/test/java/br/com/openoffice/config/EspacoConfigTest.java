package br.com.openoffice.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class EspacoConfigTest {

    @Test
    @DisplayName("Texto do .env salvo em UTF-8 e lido como ISO-8859-1 volta com os acentos certos")
    void corrigeAcentosDeArquivoUtf8() {
        String original = "Segunda a sexta das 8h às 18h; sábado das 8h às 12h";
        String lidoErrado = new String(original.getBytes(StandardCharsets.UTF_8), StandardCharsets.ISO_8859_1);
        assertThat(lidoErrado).isNotEqualTo(original);
        assertThat(EspacoConfig.corrigirAcentos(lidoErrado)).isEqualTo(original);
    }

    @Test
    @DisplayName("Texto já correto (arquivo em ISO-8859-1 ou sem acentos) não é alterado")
    void naoMexeEmTextoCorreto() {
        assertThat(EspacoConfig.corrigirAcentos("Sábado das 8h às 12h")).isEqualTo("Sábado das 8h às 12h");
        assertThat(EspacoConfig.corrigirAcentos("Bright Coworking")).isEqualTo("Bright Coworking");
        assertThat(EspacoConfig.corrigirAcentos(null)).isNull();
    }
}
