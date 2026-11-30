package br.com.openoffice.service.mensagem;

import br.com.openoffice.model.reserva.Reserva;

/**
 * Evento publicado pelo serviço de reservas. A central de mensagens escuta e avisa o membro
 * no WhatsApp, sem que as reservas precisem conhecer a central (evita dependência circular).
 */
public record AvisoReserva(Reserva reserva, Tipo tipo, String motivo) {

    public enum Tipo { CONFIRMADA, CANCELADA_PELA_ADMINISTRACAO }
}
