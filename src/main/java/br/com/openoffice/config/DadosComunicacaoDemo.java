package br.com.openoffice.config;

import br.com.openoffice.model.enderecofiscal.Correspondencia;
import br.com.openoffice.model.enderecofiscal.EmpresaDomiciliada;
import br.com.openoffice.model.enderecofiscal.PlanoEndereco;
import br.com.openoffice.model.enderecofiscal.TipoCorrespondencia;
import br.com.openoffice.model.mensagem.AutorMensagem;
import br.com.openoffice.model.mensagem.Conversa;
import br.com.openoffice.model.mensagem.Mensagem;
import br.com.openoffice.model.mensagem.OrigemContato;
import br.com.openoffice.model.pessoa.Membro;
import br.com.openoffice.model.reserva.Reserva;
import br.com.openoffice.repository.ConversaRepository;
import br.com.openoffice.repository.CorrespondenciaRepository;
import br.com.openoffice.repository.EmpresaDomiciliadaRepository;
import br.com.openoffice.repository.ReservaRepository;
import br.com.openoffice.repository.UsuarioRepository;
import br.com.openoffice.util.Formatador;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.Optional;

/**
 * Dados de demonstração do endereço fiscal e da central de mensagens: empresas fictícias,
 * correspondências em várias etapas e conversas de WhatsApp. Roda depois dos dados iniciais
 * e só uma vez (se ainda não houver empresas cadastradas).
 */
@Component
@Order(2)
public class DadosComunicacaoDemo implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DadosComunicacaoDemo.class);
    private static final DateTimeFormatter DIA_HORA = DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final EmpresaDomiciliadaRepository empresas;
    private final CorrespondenciaRepository correspondencias;
    private final ConversaRepository conversas;
    private final UsuarioRepository usuarios;
    private final ReservaRepository reservas;
    private final EspacoConfig espaco;
    private final Clock relogio;
    private final boolean criarDemonstracao;
    private LocalDateTime agora;

    public DadosComunicacaoDemo(EmpresaDomiciliadaRepository empresas, CorrespondenciaRepository correspondencias,
                                ConversaRepository conversas, UsuarioRepository usuarios, ReservaRepository reservas,
                                EspacoConfig espaco, Clock relogio,
                                @Value("${openoffice.dados-demonstracao:true}") boolean criarDemonstracao) {
        this.empresas = empresas;
        this.correspondencias = correspondencias;
        this.conversas = conversas;
        this.usuarios = usuarios;
        this.reservas = reservas;
        this.espaco = espaco;
        this.relogio = relogio;
        this.criarDemonstracao = criarDemonstracao;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!criarDemonstracao || empresas.contar() > 0 || conversas.contar() > 0) {
            return;
        }
        agora = LocalDateTime.now(relogio).withSecond(0).withNano(0);
        LocalDate hoje = agora.toLocalDate();

        EmpresaDomiciliada piaui = empresa("Piauí Digital Marketing Ltda", "41.207.318/0001-52", "Camila Rocha",
                "(86) 99811-4401", "camila@piauidigital.com.br", PlanoEndereco.FISCAL, hoje.minusDays(20));
        EmpresaDomiciliada nogueira = empresa("Nogueira Engenharia ME", "38.514.902/0001-07", "Paulo Nogueira",
                "(86) 99812-3302", "paulo@nogueiraeng.com.br", PlanoEndereco.FISCAL, hoje.minusDays(12));
        EmpresaDomiciliada lumen = empresa("Lumen Psicologia Ltda", "45.871.226/0001-30", "Juliana Costa",
                "(86) 99813-2203", "contato@lumenpsi.com.br", PlanoEndereco.FLEXIVEL, hoje.minusDays(25));
        EmpresaDomiciliada sertao = empresa("Sertão Tech Soluções Ltda", "33.640.155/0001-81", "Rafael Andrade",
                "(86) 99814-1104", "rafael@sertaotech.com.br", PlanoEndereco.FISCAL, hoje.minusDays(42));
        EmpresaDomiciliada carvalho = empresa("Carvalho Advocacia", "29.118.473/0001-66", "Débora Carvalho",
                "(86) 99815-0005", "debora@carvalhoadv.com.br", PlanoEndereco.FISCAL, hoje.minusDays(8));
        EmpresaDomiciliada bemEstar = empresa("Bem Estar Nutrição", "52.306.884/0001-19", "Larissa Moura",
                "(86) 99816-9906", "larissa@bemestarnutri.com.br", PlanoEndereco.FISCAL, hoje.minusDays(16));
        EmpresaDomiciliada rota = empresa("Rota Norte Logística Ltda", "27.455.690/0001-48", "Edson Pereira",
                "(86) 99817-8807", "", PlanoEndereco.FISCAL, hoje.minusDays(3));
        EmpresaDomiciliada atlas = empresa("Atlas Consultoria Empresarial", "47.932.051/0001-75", "Marcelo Tavares",
                "(86) 99818-7708", "marcelo@atlasconsult.com.br", PlanoEndereco.FLEXIVEL, hoje.minusDays(5));
        empresa("Vértice Arquitetura", "36.780.214/0001-93", "Bianca Lopes", "(86) 99819-6609",
                "bianca@verticearq.com.br", PlanoEndereco.COMERCIAL, hoje.minusDays(18));
        rota.iniciarDesligamento(agora.minusDays(2));
        empresas.salvar(rota);

        // Correspondências em todas as etapas
        Correspondencia receita = carta(piaui, "Receita Federal", TipoCorrespondencia.JUDICIAL_FISCAL,
                "Envelope com AR assinado pela recepção", "4821", agora.minusHours(3));
        Correspondencia tj = carta(carvalho, "Tribunal de Justiça do Piauí", TipoCorrespondencia.JUDICIAL_FISCAL,
                "Intimação", "3307", agora.minusDays(1).minusHours(2));
        tj.confirmar(agora.minusDays(1).minusHours(1));
        correspondencias.salvar(tj);
        Correspondencia banco = carta(nogueira, "Banco do Brasil", TipoCorrespondencia.COMUM, "", "9150",
                agora.minusDays(1).minusHours(5));
        Correspondencia encomenda = carta(atlas, "Correios (encomenda)", TipoCorrespondencia.REGISTRADA,
                "Caixa pequena", "6672", agora.minusDays(2));
        encomenda.confirmar(agora.minusDays(2).plusHours(1));
        correspondencias.salvar(encomenda);
        Correspondencia prefeitura = carta(lumen, "Prefeitura de Teresina (SEMF)", TipoCorrespondencia.COMUM, "",
                "1209", agora.minusDays(4));
        prefeitura.retirar("1209", "Juliana Costa", agora.minusDays(3));
        correspondencias.salvar(prefeitura);
        Correspondencia sefaz = carta(sertao, "SEFAZ-PI", TipoCorrespondencia.JUDICIAL_FISCAL, "Notificação", "7734",
                agora.minusDays(6));
        sefaz.digitalizar(agora.minusDays(5));
        correspondencias.salvar(sefaz);
        Correspondencia cartao = carta(bemEstar, "Operadora de cartão", TipoCorrespondencia.COMUM, "", "5581",
                agora.minusDays(7));
        cartao.retirar("5581", "Larissa Moura", agora.minusDays(6));
        correspondencias.salvar(cartao);

        // Conversas de WhatsApp
        Conversa camila = conversaEmpresa(piaui);
        camila.adicionar(new Mensagem(AutorMensagem.SISTEMA, avisoUrgente(piaui, receita), agora.minusHours(3).plusMinutes(1)));
        conversas.salvar(camila);

        Conversa debora = conversaEmpresa(carvalho);
        debora.adicionar(new Mensagem(AutorMensagem.SISTEMA, avisoUrgente(carvalho, tj), agora.minusDays(1).minusHours(2)));
        debora.adicionar(new Mensagem(AutorMensagem.CLIENTE, "Recebido, obrigada! Passo amanhã cedo para pegar.",
                agora.minusDays(1).minusHours(1)));
        debora.adicionar(new Mensagem(AutorMensagem.IA, "Perfeito, Débora! A intimação fica guardada na recepção. "
                + "É só informar o código *" + tj.getCodigoRetirada() + "* na retirada.", agora.minusDays(1).minusHours(1)));
        conversas.salvar(debora);

        Conversa edson = conversaEmpresa(rota);
        edson.adicionar(new Mensagem(AutorMensagem.SISTEMA, "Comunicado: o contrato de endereço fiscal da *"
                + rota.getRazaoSocial() + "* está sendo encerrado. Pedimos que o endereço do CNPJ seja alterado até "
                + Formatador.data(hoje.plusDays(28)) + ". Depois dessa data, as correspondências serão devolvidas ao "
                + "remetente.", agora.minusDays(2)));
        edson.marcarComoLida();
        conversas.salvar(edson);

        Conversa rafael = conversaEmpresa(sertao);
        rafael.adicionar(new Mensagem(AutorMensagem.SISTEMA, "Olá, Rafael. A mensalidade do endereço fiscal da *"
                + sertao.getRazaoSocial() + "* (" + Formatador.moeda(sertao.getMensalidade()) + ") está em aberto. "
                + "Posso enviar o Pix para regularizar?", agora.minusDays(2).withHour(9)));
        conversas.salvar(rafael);

        Conversa mariana = new Conversa("Mariana Alves", "(86) 99922-3145", OrigemContato.LEAD, null,
                agora.minusDays(1));
        LocalDateTime noite = agora.minusDays(1).withHour(22).withMinute(14);
        mariana.adicionar(new Mensagem(AutorMensagem.CLIENTE, "Boa noite! Vocês têm endereço fiscal? Sou MEI de design gráfico.", noite));
        mariana.adicionar(new Mensagem(AutorMensagem.IA, "Boa noite, Mariana! Temos sim. O *endereço fiscal* sai por "
                + Formatador.moeda(espaco.getPrecoEnderecoFiscal()) + "/mês e serve para MEI de serviços como o seu. "
                + "Toda correspondência é avisada aqui no WhatsApp na hora, com código de retirada. "
                + "Quer que eu explique como funciona a contratação?", noite.plusMinutes(1)));
        mariana.adicionar(new Mensagem(AutorMensagem.CLIENTE, "Quero sim! Posso ir conhecer amanhã à tarde?", noite.plusMinutes(4)));
        mariana.adicionar(new Mensagem(AutorMensagem.IA, "Que ótimo! Vou pedir para a equipe confirmar o horário da "
                + "sua visita amanhã à tarde. Prefere entre 14h e 16h ou depois das 16h?", noite.plusMinutes(5)));
        mariana.pedirAtencao("Quer agendar uma visita");
        conversas.salvar(mariana);

        Conversa lucas = new Conversa("Lucas Ferreira", "(86) 99933-4156", OrigemContato.LEAD, null,
                agora.minusHours(1));
        lucas.adicionar(new Mensagem(AutorMensagem.CLIENTE, "Bom dia, tem sala de reunião para 6 pessoas amanhã à tarde?",
                agora.minusMinutes(50)));
        lucas.adicionar(new Mensagem(AutorMensagem.IA, "Bom dia, Lucas! Temos sim: a *Sala Reunião 1* comporta até "
                + "8 pessoas. Para reservar, é só fazer o cadastro no nosso site, escolher o horário livre na agenda e "
                + "pagar por Pix. Quer que eu te mande os horários livres de amanhã?", agora.minusMinutes(49)));
        conversas.salvar(lucas);

        usuarios.listarTodos().stream().filter(Membro.class::isInstance).map(Membro.class::cast).findFirst()
                .ifPresent(this::conversaMembro);

        log.info("Dados de demonstração do endereço fiscal e da central de mensagens criados.");
    }

    private EmpresaDomiciliada empresa(String razao, String cnpj, String responsavel, String whatsapp, String email,
                                       PlanoEndereco plano, LocalDate inicio) {
        java.math.BigDecimal preco = switch (plano) {
            case COMERCIAL -> espaco.getPrecoEnderecoComercial();
            case FISCAL -> espaco.getPrecoEnderecoFiscal();
            case FLEXIVEL -> espaco.getPrecoPlanoFlexivel();
        };
        return empresas.salvar(new EmpresaDomiciliada(razao, cnpj, responsavel, whatsapp, email, plano, preco,
                Math.max(1, Math.min(28, inicio.getDayOfMonth())), inicio));
    }

    private Correspondencia carta(EmpresaDomiciliada e, String remetente, TipoCorrespondencia tipo, String obs,
                                  String codigo, LocalDateTime recebida) {
        Correspondencia c = new Correspondencia(e, remetente, tipo, obs, codigo, recebida);
        c.registrarAviso(recebida.plusMinutes(1));
        return correspondencias.salvar(c);
    }

    private Conversa conversaEmpresa(EmpresaDomiciliada e) {
        return new Conversa(e.getResponsavel() + " · " + e.getRazaoSocial(), e.getWhatsapp(), OrigemContato.EMPRESA,
                e.getId(), agora);
    }

    private String avisoUrgente(EmpresaDomiciliada e, Correspondencia c) {
        return "⚠️ *Correspondência urgente* para a *" + e.getRazaoSocial() + "*: chegou uma correspondência de *"
                + c.getRemetente() + "* (judicial ou fiscal). Esse tipo costuma ter prazo. Código de retirada: *"
                + c.getCodigoRetirada() + "*. Responda esta mensagem para confirmar que recebeu o aviso, ou peça a "
                + "digitalização.";
    }

    private void conversaMembro(Membro m) {
        Optional<Reserva> proxima = reservas.listarTodos().stream()
                .filter(r -> m.getId().equals(r.getMembroId()) && r.isAtiva() && r.getInicio().isAfter(agora))
                .min(Comparator.comparing(Reserva::getInicio));
        if (proxima.isEmpty() || Conversa.normalizarTelefone(m.getTelefone()).length() < 10) {
            return;
        }
        Reserva r = proxima.get();
        Conversa c = new Conversa(m.getNome(), m.getTelefone(), OrigemContato.MEMBRO, m.getId(), agora);
        c.adicionar(new Mensagem(AutorMensagem.SISTEMA, "Olá, " + m.getPrimeiroNome() + "! Sua reserva está confirmada: *"
                + r.getEspacoNome() + "*, " + r.getInicio().format(DIA_HORA) + " até " + r.getFim().format(HORA)
                + ". Te esperamos!", agora.minusHours(5)));
        c.adicionar(new Mensagem(AutorMensagem.CLIENTE, "Obrigada! Consigo levar um convidado?", agora.minusHours(4)));
        c.adicionar(new Mensagem(AutorMensagem.IA, "Consegue sim, " + m.getPrimeiroNome() + "! Você pode trazer até "
                + "3 visitantes ao mesmo tempo. É só cadastrar o nome e o documento em \"Visitantes\" no site.",
                agora.minusHours(4)));
        c.marcarComoLida();
        conversas.salvar(c);
    }
}
