# Referência: arquitetura Always-On Agents (agentes proativos)

Resumo de um vídeo baseado em um artigo da Anthropic, com adaptações para produção. Guardado como referência para os agentes da ARKA (ex.: protótipo Bloom).

"Always-on" não significa processo ligado o tempo todo: o agente é **assíncrono e orientado a eventos**, e parece sempre ativo porque é proativo.

## 1. Fluxo principal (5 componentes)
1. **Handler** (API/endpoint): recebe a entrada (WhatsApp, Slack, e-mail) e grava na fila. Não chama o agente direto.
2. **Event Box** (fila de eventos): campos mínimos `data`, `o_que_aconteceu`, `sessao`, `status`. Mensagens seguidas do mesmo usuário podem ser agrupadas antes do processamento.
3. **Workers**: consomem a fila e acionam o agente. Vários em paralelo, mas **um usuário por vez** em cada execução.
4. **Agente**: loop normal com tools e memória.
5. **Outbox**: fila que dispara a resposta ao usuário.

## 2. Proatividade
- O agente tem tools de **timer/follow-up** que gravam agendamentos no banco, e também pode gerenciá-los ou cancelá-los.
- Um **background job** verifica os agendamentos (ou recebe **webhooks**) e insere um novo evento na Event Box, reativando o agente sem mensagem do usuário.

## 3. Memória (carregada a cada turno)
- **Instrução**: diretrizes do usuário numa camada separada (em produção, colunas de tabela em vez de `.md`).
- **Mensagens/threads**: escolher entre thread única contínua (estilo WhatsApp) ou uma thread por execução.
- **Index**: referências às notas e ao progresso das tarefas, para dar continuidade entre execuções.
- **Notas e progresso via tools**: o agente grava e atualiza.
- Tudo isso entra no contexto, então é preciso **engenharia de contexto** para não sobrecarregar.

## 4. Decisões e trade-offs
- **Permissões**: além de pedir confirmação, definir quem pode usar qual tool (RBAC, validação na entrada da tool).
- **Quem decide enviar a mensagem**:
  - *Tool sender* (proposta da Anthropic): o agente decide se envia ou fica em silêncio.
  - *Decision model* (alternativa): o agente devolve o resultado ao worker, e um modelo separado decide entre mandar para a Outbox ou silenciar (com flag "ignorado" para debug). Tira carga do agente principal.

## 5. Pilares para dominar
1. Sistemas assíncronos: filas, workers e background jobs (dá para fazer com PostgreSQL e ferramentas open source).
2. Engenharia de contexto.
3. Divisão de responsabilidades: o que fica no agente e o que fica no sistema (worker, decision model).

## Relação com o protótipo Bloom (a avaliar)
- Hoje o fluxo é síncrono: o webhook do WhatsApp chama o agente direto. O próximo passo natural é Handler → Event Box (tabela no PostgreSQL) → Worker → Outbox.
- Lembretes de véspera, follow-ups e alertas de contrato são **timers**: cabem no background job que insere eventos.
- As travas já implementadas (20 interações/hora, franquia de 300 disparos, janela de 12 mensagens + resumo) se encaixam respectivamente no worker, na Outbox e na engenharia de contexto.
- Agrupar mensagens seguidas do mesmo cliente na Event Box reduz chamadas à IA e o custo.
