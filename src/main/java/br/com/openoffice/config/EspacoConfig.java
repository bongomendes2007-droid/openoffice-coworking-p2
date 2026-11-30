package br.com.openoffice.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

/**
 * Dados do coworking que mudam de cliente para cliente: nome, endereço, horários e preços
 * do endereço fiscal. Ficam no application.properties ou no arquivo .env, então a mesma
 * instalação serve para qualquer espaço sem mexer no código.
 */
@Component
public class EspacoConfig {

    private final String nome;
    private final String sigla;
    private final String endereco;
    private final String horario;
    private final String whatsapp;
    private final BigDecimal precoEnderecoComercial;
    private final BigDecimal precoEnderecoFiscal;
    private final BigDecimal precoPlanoFlexivel;
    private final String informacoesExtras;
    private final br.com.openoffice.util.Tema tema;

    public EspacoConfig(@Value("${espaco.nome:OpenOffice Coworking}") String nome,
                        @Value("${espaco.sigla:OO}") String sigla,
                        @Value("${espaco.endereco:Av. Exemplo, 100 - Teresina, PI}") String endereco,
                        @Value("${espaco.horario:Segunda a sexta das 8h às 18h; sábado das 8h às 12h}") String horario,
                        @Value("${espaco.whatsapp:(86) 90000-0000}") String whatsapp,
                        @Value("${espaco.preco.endereco-comercial:79.90}") BigDecimal precoEnderecoComercial,
                        @Value("${espaco.preco.endereco-fiscal:119.90}") BigDecimal precoEnderecoFiscal,
                        @Value("${espaco.preco.plano-flexivel:299.90}") BigDecimal precoPlanoFlexivel,
                        @Value("${espaco.informacoes-extras:}") String informacoesExtras,
                        @Value("${espaco.cor.primaria:#1f6f5c}") String corPrimaria,
                        @Value("${espaco.cor.destaque:#c98a1b}") String corDestaque) {
        this.nome = corrigirAcentos(nome);
        this.sigla = corrigirAcentos(sigla);
        this.endereco = corrigirAcentos(endereco);
        this.horario = corrigirAcentos(horario);
        this.whatsapp = corrigirAcentos(whatsapp);
        this.precoEnderecoComercial = precoEnderecoComercial;
        this.precoEnderecoFiscal = precoEnderecoFiscal;
        this.precoPlanoFlexivel = precoPlanoFlexivel;
        this.informacoesExtras = corrigirAcentos(informacoesExtras);
        this.tema = new br.com.openoffice.util.Tema(corPrimaria, corDestaque);
    }

    /** Cores da marca do cliente (e os tons calculados a partir delas). */
    public br.com.openoffice.util.Tema getTema() {
        return tema;
    }

    /**
     * O Spring lê o arquivo .env como ISO-8859-1. Se ele foi salvo em UTF-8 (o padrão dos editores),
     * "às" chega como "Ã s". Aqui o texto é reconvertido, então os dois formatos funcionam.
     */
    static String corrigirAcentos(String texto) {
        if (texto == null || !(texto.contains("Ã") || texto.contains("Â"))) {
            return texto;
        }
        String convertido = new String(texto.getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8);
        return convertido.contains("\uFFFD") ? texto : convertido;
    }

    public String getNome() {
        return nome;
    }

    public String getSigla() {
        return sigla;
    }

    public String getEndereco() {
        return endereco;
    }

    public String getHorario() {
        return horario;
    }

    public String getWhatsapp() {
        return whatsapp;
    }

    public BigDecimal getPrecoEnderecoComercial() {
        return precoEnderecoComercial;
    }

    public BigDecimal getPrecoEnderecoFiscal() {
        return precoEnderecoFiscal;
    }

    public BigDecimal getPrecoPlanoFlexivel() {
        return precoPlanoFlexivel;
    }

    public String getInformacoesExtras() {
        return informacoesExtras;
    }
}
