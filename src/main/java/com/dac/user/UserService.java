package com.dac.user;

import com.dac.outbox.OutboxEvent;
import com.dac.outbox.OutboxRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserH2DAO userH2DAO;
    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public UserService(UserH2DAO userH2DAO,
                       OutboxRepository outboxRepository,
                       ObjectMapper objectMapper) {
        this.userH2DAO = userH2DAO;
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    /** 1a perna do SAGA — criação */
    @Transactional
    public User createUser(User user) {
        log.info("[SAGA] Criando usuário: {}", user.getEmail());
        user.setId(UUID.randomUUID().toString());
        User saved = userH2DAO.save(user);
        log.info("[SAGA] User salvo no H2 com ID: {}", saved.getId());
        saveOutboxEvent(saved.getId(), "USER_CREATED", saved);
        return saved;
    }

    /** 1a perna do SAGA — atualização */
    @Transactional
    public User updateUser(String id, User updatedData) {
        log.info("[SAGA] Atualizando usuário: {}", id);
        User existing = userH2DAO.findById(id)
                .orElseThrow(() -> new RuntimeException("Usuário não encontrado: " + id));
        existing.setName(updatedData.getName());
        existing.setEmail(updatedData.getEmail());
        User saved = userH2DAO.save(existing);
        log.info("[SAGA] User atualizado no H2 com ID: {}", saved.getId());
        saveOutboxEvent(saved.getId(), "USER_UPDATED", saved);
        return saved;
    }

    /** 1a perna do SAGA — deleção */
    @Transactional
    public void deleteUser(String id) {
        log.info("[SAGA] Deletando usuário: {}", id);
        User existing = userH2DAO.findById(id)
                .orElseThrow(() -> new RuntimeException("Usuário não encontrado: " + id));
        userH2DAO.deleteById(id);
        log.info("[SAGA] User deletado do H2 com ID: {}", id);
        // Payload completo para permitir compensação (re-criação no H2)
        saveOutboxEvent(id, "USER_DELETED", existing);
    }

    /**
     * Serializa o payload e persiste o OutboxEvent na mesma transação (@Transactional).
     * Falha aqui causa rollback de toda a operação, garantindo atomicidade.
     */
    private void saveOutboxEvent(String aggregateId, String eventType, Object payload) {
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Falha ao serializar payload [" + eventType + "]", e);
        }
        OutboxEvent event = new OutboxEvent(aggregateId, eventType, json, OutboxEvent.Status.PENDING);
        OutboxEvent saved = outboxRepository.save(event);
        log.info("[SAGA] OutboxEvent '{}' criado com ID: {}", eventType, saved.getId());
    }
}
