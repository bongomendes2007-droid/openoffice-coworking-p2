package br.com.openoffice.service.mensagem;

import br.com.openoffice.config.EspacoConfig;
import br.com.openoffice.model.enderecofiscal.Correspondencia;
import br.com.openoffice.model.mensagem.Conversa;
import br.com.openoffice.model.mensagem.Mensagem;
import br.com.openoffice.model.reserva.Reserva;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

/**
 * Atendente por regras: usado quando não há chave de IA configurada ou quando a IA falha.
 * Responde as perguntas mais comuns com os dados reais do sistema (preços, agenda, correspondências).
 */
@Component
public class AtendenteRegras {

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final BaseConhecimento base;
    private final Clock relogio;

    public AtendenteRegras(BaseConhecimento base, Clock relogio) {
        this.base = base;
        this.relogio = relogio;
    }

    static String normalizar(String texto) {
        String semAcento = Normalizer.normalize(texto == null ? "" : texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return semAcento.toLowerCase();
    }

    static boolean contem(String texto, String... termos) {
        for (String t : termos) {
            if (texto.contains(t)) {
                return true;
            }
        }
        return false;
    }

    /** Pedidos explícitos para falar com uma pessoa. */
    public static boolean pedeHumano(String texto) {
        String t = normalizar(texto);
        return contem(t, "falar com alguem", "falar com uma pessoa", "falar com atendente", "atendente humano",
                "pessoa de verdade", "quero um humano", "falar com humano", "falar com o responsavel",
                "falar com a recepcao", "falar com o gerente");
    }

    /** Interesse em conhecer o espaço: a equipe precisa confirmar o horário. */
    public static boolean pedeVisita(String texto) {
        String t = normalizar(texto);
        return contem(t, "visita", "conhecer o espaco", "conhecer o coworking", "passar ai", "ir ai conhecer");
    }

    public String responder(Conversa conversa) {
        String ultima = conversa.getUltimaMensagem().map(Mensagem::getTexto).orElse("");
        String t = normalizar(ultima);
        EspacoConfig e = base.getEspaco();
        LocalDate hoje = LocalDate.now(relogio);

        Optional<String> sobreCorrespondencia = base.empresaDe(conversa)
                .filter(x -> contem(t, "correspond", "carta", "chegou", "encomenda", "documento", "codigo"))
                .map(empresa -> {
                    List<Correspondencia> pend = base.pendentesDaEmpresa(empresa.getId());
                    if (pend.isEmpty()) {
                        return "Por enquanto não há nenhuma correspondência aguardando para a *"
                                + empresa.getRazaoSocial() + "*. Assim que chegar algo, eu aviso você aqui na hora.";
                    }
                    StringBuilder sb = new StringBuilder("Há " + pend.size()
                            + (pend.size() == 1 ? " correspondência" : " correspondências") + " aguardando retirada:\n");
                    pend.forEach(x -> sb.append("• ").append(x.getRemetente()).append(" (recebida em ")
                            .append(x.getRecebidaEm().format(DIA)).append("), código *").append(x.getCodigoRetirada())
                            .append("*\n"));
                    sb.append("Basta informar o código na recepção. Se preferir, peço a digitalização.");
                    return sb.toString();
                });
        if (sobreCorrespondencia.isPresent()) {
            return sobreCorrespondencia.get();
        }

        Optional<String> sobreReservas = base.membroDe(conversa)
                .filter(m -> contem(t, "minha reserva", "minhas reservas", "reservei", "meu horario"))
                .map(m -> {
                    List<Reserva> prox = base.proximasDoMembro(m.getId());
                    if (prox.isEmpty()) {
                        return "Você não tem reservas futuras no momento. Quer que eu veja os horários livres?";
                    }
                    StringBuilder sb = new StringBuilder("Suas próximas reservas:\n");
                    prox.forEach(r -> sb.append("• ").append(r.getEspacoNome()).append(", ")
                            .append(r.getInicio().format(DIA)).append(" das ").append(r.getInicio().format(HORA))
                            .append(" às ").append(r.getFim().format(HORA)).append("\n"));
                    return sb.toString().trim();
                });
        if (sobreReservas.isPresent()) {
            return sobreReservas.get();
        }

        if (pedeVisita(ultima)) {
            return "Que ótimo! Vou pedir para a equipe confirmar o melhor horário da sua visita. "
                    + "Qual dia e período ficam melhor para você?";
        }
        if (contem(t, "fiscal", "cnpj", "mei", "endereco comercial", "endereco para empresa", "escritorio virtual")) {
            return "Temos três opções para sua empresa:\n"
                    + "• *Endereço comercial*: " + br.com.openoffice.util.Formatador.moeda(e.getPrecoEnderecoComercial()) + "/mês\n"
                    + "• *Endereço fiscal* (registro do CNPJ): " + br.com.openoffice.util.Formatador.moeda(e.getPrecoEnderecoFiscal()) + "/mês\n"
                    + "• *Escritório flexível* (fiscal + coworking): " + br.com.openoffice.util.Formatador.moeda(e.getPrecoPlanoFlexivel()) + "/mês\n"
                    + "Toda correspondência é avisada aqui no WhatsApp na hora, com código de retirada. "
                    + "Sua empresa é MEI ou de qual atividade?";
        }
        if (contem(t, "livre", "disponivel", "disponibilidade", "vaga", "tem sala", "tem horario")) {
            boolean amanha = contem(t, "amanha");
            LocalDate dia = amanha ? hoje.plusDays(1) : hoje;
            return "Horários livres " + (amanha ? "amanhã" : "hoje") + " (" + dia.format(DIA) + "):\n"
                    + base.disponibilidade(dia) + "\nQuer que eu te ajude a reservar?";
        }
        if (contem(t, "reserv", "agendar sala", "marcar sala")) {
            return "Para reservar, é só entrar no nosso site, escolher a sala e o horário livre na agenda e pagar "
                    + "por Pix ou cartão. Se ainda não tem cadastro, leva 1 minuto. Quer que eu mostre os horários "
                    + "livres de hoje?";
        }
        if (contem(t, "horario de funcionamento", "funciona", "abre", "fecha", "atendimento")) {
            return "Nosso horário de atendimento: " + e.getHorario() + ".";
        }
        if (contem(t, "preco", "valor", "quanto custa", "quanto e", "plano", "mensal", "diaria", "hora")) {
            return "Nossos valores:\n" + base.servicos().replace("- ", "• ").trim()
                    + "\nQuer saber de alguma opção específica?";
        }
        if (contem(t, "endereco", "onde fica", "localizacao", "localiza")) {
            return "Ficamos na " + e.getEndereco() + ". Quer agendar uma visita para conhecer?";
        }
        if (contem(t, "obrigad", "valeu", "ok", "certo", "perfeito", "beleza")) {
            return "Por nada! Qualquer coisa é só chamar por aqui.";
        }
        if (contem(t, "oi", "ola", "bom dia", "boa tarde", "boa noite", "tudo bem")) {
            return "Olá! Aqui é o atendimento do *" + e.getNome() + "*. Posso ajudar com:\n"
                    + "• salas e horários livres\n• planos de coworking\n• endereço fiscal para sua empresa\n"
                    + "• agendar uma visita\nComo posso te ajudar?";
        }
        return "Não entendi muito bem, mas posso ajudar com salas e horários livres, planos de coworking, "
                + "endereço fiscal ou agendar uma visita. Se preferir, digite *falar com alguém* que eu chamo a equipe.";
    }
}
