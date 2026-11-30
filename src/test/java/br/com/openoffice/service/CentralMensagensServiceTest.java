package br.com.openoffice.service;

import br.com.openoffice.BaseIntegracaoTest;
import br.com.openoffice.enums.TipoEspaco;
import br.com.openoffice.enums.TipoPlano;
import br.com.openoffice.model.espaco.Espaco;
import br.com.openoffice.model.financeiro.DadosPagamento;
import br.com.openoffice.model.mensagem.AutorMensagem;
import br.com.openoffice.model.mensagem.Conversa;
import br.com.openoffice.model.mensagem.OrigemContato;
import br.com.openoffice.model.pessoa.Membro;
import br.com.openoffice.service.dto.SolicitacaoReserva;
import br.com.openoffice.service.mensagem.CentralMensagensService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalTime;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class CentralMensagensServiceTest extends BaseIntegracaoTest {

    private static final AtomicInteger SEQ = new AtomicInteger(1000);

    @Autowired
    private CentralMensagensService central;
    @Autowired
    private ReservaService reservas;
    @Autowired
    private MembroService membros;

    private String telefoneNovo() {
        return "(86) 97" + String.format("%03d", SEQ.incrementAndGet() % 1000) + "-" + String.format("%04d", SEQ.get());
    }

    @Test
    @DisplayName("Novo contato pergunta preço do endereço fiscal e a IA responde com os valores do espaço")
    void respondeEnderecoFiscal() {
        String tel = telefoneNovo();
        Conversa c = central.receberDoCliente(tel, "Maria", "Oi, quanto custa o endereço fiscal? Sou MEI");
        Conversa atual = central.buscar(c.getId());
        assertThat(atual.getOrigem()).isEqualTo(OrigemContato.LEAD);
        assertThat(atual.getMensagens()).hasSize(2);
        assertThat(atual.getUltimaMensagem().orElseThrow().getAutor()).isEqualTo(AutorMensagem.IA);
        assertThat(atual.getUltimaMensagem().orElseThrow().getTexto()).contains("Endereço fiscal").contains("R$");
        assertThat(atual.getNaoLidas()).isEqualTo(1);
    }

    @Test
    @DisplayName("Pedir para falar com alguém pausa a IA e sinaliza a conversa para a equipe")
    void pedeHumano() {
        Conversa c = central.receberDoCliente(telefoneNovo(), "João", "Quero falar com alguém, por favor");
        Conversa atual = central.buscar(c.getId());
        assertThat(atual.isIaAtiva()).isFalse();
        assertThat(atual.getPrecisaAtencao()).isNotNull();

        central.receberDoCliente(atual.getTelefone(), null, "Alô?");
        assertThat(central.buscar(c.getId()).getUltimaMensagem().orElseThrow().getAutor())
                .isEqualTo(AutorMensagem.CLIENTE);

        central.responderPelaEquipe(c.getId(), "Oi João, aqui é a Ana da recepção!");
        Conversa depois = central.buscar(c.getId());
        assertThat(depois.getUltimaMensagem().orElseThrow().getAutor()).isEqualTo(AutorMensagem.EQUIPE);
        assertThat(depois.getNaoLidas()).isZero();
        assertThat(depois.getPrecisaAtencao()).isNull();

        central.devolverParaIa(c.getId());
        assertThat(central.buscar(c.getId()).isIaAtiva()).isTrue();
    }

    @Test
    @DisplayName("Pergunta por horário livre usa a agenda real")
    void disponibilidade() {
        novoEspaco(TipoEspaco.SALA_REUNIAO, 8);
        Conversa c = central.receberDoCliente(telefoneNovo(), "Pedro", "Tem sala livre amanhã?");
        String resposta = central.buscar(c.getId()).getUltimaMensagem().orElseThrow().getTexto();
        assertThat(resposta).contains("Horários livres amanhã").contains("Sala de reunião");
    }

    @Test
    @DisplayName("Reserva confirmada gera aviso automático no WhatsApp do membro")
    void avisoDeReserva() {
        Membro m = novoMembro(TipoPlano.MENSAL);
        String tel = "(86) 96" + String.format("%03d", SEQ.incrementAndGet() % 1000) + "-1234";
        membros.atualizar(m.getId(), m.getNome(), m.getDocumento(), m.getEmail(), tel);
        Espaco sala = novoEspaco(TipoEspaco.SALA_REUNIAO, 8);
        reservas.reservar(membros.buscar(m.getId()), new SolicitacaoReserva(sala.getId(), AGORA.toLocalDate().plusDays(1),
                LocalTime.of(14, 0), LocalTime.of(15, 0), 2), DadosPagamento.pix());
        Conversa c = central.porTelefone(tel).orElseThrow();
        assertThat(c.getOrigem()).isEqualTo(OrigemContato.MEMBRO);
        assertThat(c.getUltimaMensagem().orElseThrow().getAutor()).isEqualTo(AutorMensagem.SISTEMA);
        assertThat(c.getUltimaMensagem().orElseThrow().getTexto()).contains("confirmada").contains(sala.getNome());
    }

    @Test
    @DisplayName("Pergunta sobre o horário responde o funcionamento, não a tabela de preços")
    void horarioDeFuncionamento() {
        Conversa c = central.receberDoCliente(telefoneNovo(), "Ana", "Qual o horário de vocês?");
        assertThat(central.buscar(c.getId()).getUltimaMensagem().orElseThrow().getTexto())
                .contains("horário de atendimento").doesNotContain("R$");
    }

    @Test
    @DisplayName("Tabela de preços não mostra R$ 0,00 para estação incluída no plano")
    void estacaoIncluidaNoPlano() {
        novoEspaco(TipoEspaco.ESTACAO, 1);
        Conversa c = central.receberDoCliente(telefoneNovo(), "Bia", "Quanto custa?");
        assertThat(central.buscar(c.getId()).getUltimaMensagem().orElseThrow().getTexto())
                .contains("incluída nos planos").doesNotContain("R$ 0,00");
    }
}
