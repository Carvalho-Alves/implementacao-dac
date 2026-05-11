package com.dac.saga;

import com.dac.outbox.OutboxEvent;
import com.dac.outbox.OutboxRepository;
import com.dac.user.User;
import com.dac.user.UserH2DAO;
import com.dac.user.UserMongo;
import com.dac.user.UserMongoDAO;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * SagaOutboxWorker — 2a perna do SAGA coreografado (Outbox Polling).
 *
 * A cada 5 s varre outbox_event em busca de registros PENDING e propaga
 * a ação correspondente ao MongoDB (consistência eventual).
 *
 * Fluxo por tipo de evento:
 *   USER_CREATED / USER_UPDATED  →  userMongoDAO.save()       →  COMPLETED
 *   USER_DELETED                 →  userMongoDAO.deleteById() →  COMPLETED
 *
 * Compensação em caso de falha no MongoDB:
 *   USER_CREATED falhou  →  deleta User do H2
 *   USER_UPDATED falhou  →  log de inconsistência (sem snapshot anterior)
 *   USER_DELETED falhou  →  re-cria User no H2 com dados do payload
 */
@Component
public class SagaOutboxWorker {

    private static final Logger log = LoggerFactory.getLogger(SagaOutboxWorker.class);

    private final OutboxRepository outboxRepository;
    private final UserMongoDAO userMongoDAO;
    private final UserH2DAO userH2DAO;
    private final ObjectMapper objectMapper;

    public SagaOutboxWorker(OutboxRepository outboxRepository,
                            UserMongoDAO userMongoDAO,
                            UserH2DAO userH2DAO,
                            ObjectMapper objectMapper) {
        this.outboxRepository = outboxRepository;
        this.userMongoDAO = userMongoDAO;
        this.userH2DAO = userH2DAO;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelay = 5000)
    public void processPendingEvents() {
        List<OutboxEvent> pending = outboxRepository.findByStatus(OutboxEvent.Status.PENDING);
        if (pending.isEmpty()) return;
        log.info("[SAGA] {} evento(s) PENDING encontrado(s).", pending.size());
        for (OutboxEvent event : pending) {
            processEvent(event);
        }
    }

    private void processEvent(OutboxEvent event) {
        try {
            User user = objectMapper.readValue(event.getPayload(), User.class);

            // --- Simulador de falha ---
            if ((user.getName() != null && user.getName().contains("FAIL_MONGO"))
                    || (user.getEmail() != null && user.getEmail().contains("FAIL_MONGO"))) {
                log.warn("[SAGA][SIMULACAO] FAIL_MONGO detectado no evento {}.", event.getId());
                throw new RuntimeException("Simulação de falha no MongoDB");
            }

            switch (event.getEventType()) {
                case "USER_CREATED":
                case "USER_UPDATED":
                    userMongoDAO.save(new UserMongo(user.getId(), user.getName(), user.getEmail()));
                    log.info("[SAGA] {} → User '{}' salvo/atualizado no MongoDB.", event.getEventType(), user.getId());
                    break;
                case "USER_DELETED":
                    userMongoDAO.deleteById(user.getId());
                    log.info("[SAGA] USER_DELETED → User '{}' removido do MongoDB.", user.getId());
                    break;
                default:
                    log.warn("[SAGA] Tipo de evento desconhecido: '{}'.", event.getEventType());
            }

            event.setStatus(OutboxEvent.Status.COMPLETED);
            outboxRepository.save(event);

        } catch (Exception mongoEx) {
            log.error("[SAGA] Falha no MongoDB para evento {} (tipo={}). Compensando.",
                    event.getId(), event.getEventType(), mongoEx);
            try {
                compensate(event);
            } catch (Exception compEx) {
                log.error("[SAGA][COMPENSACAO] Falha crítica na compensação do evento {}. Intervenção manual necessária.",
                        event.getId(), compEx);
            }
            event.setStatus(OutboxEvent.Status.FAILED);
            outboxRepository.save(event);
        }
    }

    private void compensate(OutboxEvent event) throws Exception {
        switch (event.getEventType()) {
            case "USER_CREATED":
                // Desfaz: remove do H2, pois o User não chegou ao MongoDB
                userH2DAO.deleteById(event.getAggregateId());
                log.warn("[SAGA][COMPENSACAO] USER_CREATED revertido: User '{}' removido do H2.", event.getAggregateId());
                break;
            case "USER_UPDATED":
                // Sem snapshot anterior — inconsistência deve ser resolvida manualmente
                log.error("[SAGA][COMPENSACAO] USER_UPDATED: impossível restaurar estado anterior de '{}'. Intervenção manual necessária.",
                        event.getAggregateId());
                break;
            case "USER_DELETED":
                // Desfaz: re-cria o User no H2 com os dados do payload
                User user = objectMapper.readValue(event.getPayload(), User.class);
                userH2DAO.save(user);
                log.warn("[SAGA][COMPENSACAO] USER_DELETED revertido: User '{}' re-criado no H2.", event.getAggregateId());
                break;
            default:
                log.warn("[SAGA][COMPENSACAO] Tipo desconhecido: '{}'.", event.getEventType());
        }
    }
}
