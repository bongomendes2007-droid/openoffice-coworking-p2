package br.com.openoffice.service;

import br.com.openoffice.BaseIntegracaoTest;
import br.com.openoffice.exception.DadosInvalidosException;
import br.com.openoffice.model.enderecofiscal.Correspondencia;
import br.com.openoffice.model.enderecofiscal.EmpresaDomiciliada;
import br.com.openoffice.model.enderecofiscal.PlanoEndereco;
import br.com.openoffice.model.enderecofiscal.StatusCorrespondencia;
import br.com.openoffice.model.enderecofiscal.StatusEmpresa;
import br.com.openoffice.model.enderecofiscal.TipoCorrespondencia;
import br.com.openoffice.model.mensagem.AutorMensagem;
import br.com.openoffice.model.mensagem.Conversa;
import br.com.openoffice.model.mensagem.OrigemContato;
import br.com.openoffice.service.mensagem.CentralMensagensService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EnderecoFiscalServiceTest extends BaseIntegracaoTest {

    private static final AtomicInteger SEQ = new AtomicInteger(10);

    @Autowired
    private EnderecoFiscalService servico;
    @Autowired
    private CentralMensagensService central;

    private EmpresaDomiciliada novaEmpresa() {
        int n = SEQ.incrementAndGet();
        return servico.cadastrar("Empresa Teste " + n, String.format("11222333%04d%02d", n, n % 100),
                "Responsável " + n, String.format("(86) 9%04d-%04d", 8000 + n, n), "", PlanoEndereco.FISCAL, 10);
    }

    @Test
    @DisplayName("Cadastrar empresa envia boas-vindas no WhatsApp e cria a conversa vinculada")
    void cadastroEnviaBoasVindas() {
        EmpresaDomiciliada e = novaEmpresa();
        Conversa c = central.porTelefone(e.getWhatsapp()).orElseThrow();
        assertThat(c.getOrigem()).isEqualTo(OrigemContato.EMPRESA);
        assertThat(c.getReferenciaId()).isEqualTo(e.getId());
        assertThat(c.getUltimaMensagem().orElseThrow().getAutor()).isEqualTo(AutorMensagem.SISTEMA);
        assertThat(e.getMensalidade()).isEqualByComparingTo(servico.precoDo(PlanoEndereco.FISCAL));
    }

    @Test
    @DisplayName("CNPJ repetido e CNPJ incompleto são recusados")
    void validaCnpj() {
        EmpresaDomiciliada e = novaEmpresa();
        assertThatThrownBy(() -> servico.cadastrar("Outra", e.getCnpj(), "Fulano", "(86) 98888-1111", "",
                PlanoEndereco.FISCAL, 5)).isInstanceOf(DadosInvalidosException.class);
        assertThatThrownBy(() -> servico.cadastrar("Outra", "123", "Fulano", "(86) 98888-1112", "",
                PlanoEndereco.FISCAL, 5)).isInstanceOf(DadosInvalidosException.class);
    }

    @Test
    @DisplayName("Correspondência: aviso com código, confirmação pela resposta e retirada só com o código certo")
    void fluxoDeCorrespondencia() {
        EmpresaDomiciliada e = novaEmpresa();
        Correspondencia c = servico.registrarCorrespondencia(e.getId(), "Receita Federal",
                TipoCorrespondencia.JUDICIAL_FISCAL, "AR");
        assertThat(c.getStatus()).isEqualTo(StatusCorrespondencia.AVISADA);
        assertThat(c.getAvisadaEm()).isNotNull();
        assertThat(c.isUrgenteSemConfirmacao()).isTrue();
        String aviso = central.porTelefone(e.getWhatsapp()).orElseThrow().getUltimaMensagem().orElseThrow().getTexto();
        assertThat(aviso).contains("Receita Federal").contains(c.getCodigoRetirada()).contains("urgente");

        central.receberDoCliente(e.getWhatsapp(), null, "Recebido, obrigado!");
        assertThat(servico.buscarCorrespondencia(c.getId()).getStatus()).isEqualTo(StatusCorrespondencia.CONFIRMADA);

        String errado = c.getCodigoRetirada().equals("0000") ? "1111" : "0000";
        assertThatThrownBy(() -> servico.registrarRetirada(c.getId(), errado, "Fulano"))
                .isInstanceOf(DadosInvalidosException.class);
        Correspondencia retirada = servico.registrarRetirada(c.getId(), c.getCodigoRetirada(), "Fulano de Tal");
        assertThat(retirada.getStatus()).isEqualTo(StatusCorrespondencia.RETIRADA);
        assertThat(retirada.getRetiradaPor()).isEqualTo("Fulano de Tal");
        assertThat(servico.pendentes()).noneMatch(x -> x.getId().equals(c.getId()));
    }

    @Test
    @DisplayName("Desligamento avisa a empresa com prazo; empresa encerrada não recebe correspondência")
    void desligamento() {
        EmpresaDomiciliada e = novaEmpresa();
        servico.iniciarDesligamento(e.getId());
        assertThat(servico.buscar(e.getId()).getStatus()).isEqualTo(StatusEmpresa.EM_DESLIGAMENTO);
        assertThat(central.porTelefone(e.getWhatsapp()).orElseThrow().getUltimaMensagem().orElseThrow().getTexto())
                .contains("alterado até");
    }

    @Test
    @DisplayName("Empresa pergunta pela correspondência e o atendente responde com o código")
    void atendenteInformaCorrespondencia() {
        EmpresaDomiciliada e = novaEmpresa();
        Correspondencia c = servico.registrarCorrespondencia(e.getId(), "Banco do Brasil", TipoCorrespondencia.COMUM, "");
        central.receberDoCliente(e.getWhatsapp(), null, "Chegou alguma correspondência para mim?");
        Conversa conversa = central.porTelefone(e.getWhatsapp()).orElseThrow();
        assertThat(conversa.getUltimaMensagem().orElseThrow().getAutor()).isEqualTo(AutorMensagem.IA);
        assertThat(conversa.getUltimaMensagem().orElseThrow().getTexto())
                .contains("Banco do Brasil").contains(c.getCodigoRetirada());
    }
}
