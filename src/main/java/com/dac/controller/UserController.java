package com.dac.controller;

import com.dac.outbox.OutboxEvent;
import com.dac.outbox.OutboxRepository;
import com.dac.user.User;
import com.dac.user.UserH2DAO;
import com.dac.user.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/users")
public class UserController {

    private static final Logger log = LoggerFactory.getLogger(UserController.class);

    private final UserService userService;
    private final UserH2DAO userH2DAO;
    private final OutboxRepository outboxRepository;

    public UserController(UserService userService,
                          UserH2DAO userH2DAO,
                          OutboxRepository outboxRepository) {
        this.userService = userService;
        this.userH2DAO = userH2DAO;
        this.outboxRepository = outboxRepository;
    }

    /** POST /users — 1a perna SAGA (USER_CREATED) via UserService */
    @PostMapping
    public ResponseEntity<User> createUser(@RequestBody User user) {
        log.info("[REST] POST /users email={}", user.getEmail());
        return ResponseEntity.ok(userService.createUser(user));
    }

    /** GET /users — leitura direta do H2 (sem SAGA) */
    @GetMapping
    public ResponseEntity<List<User>> getAllUsers() {
        return ResponseEntity.ok(userH2DAO.findAll());
    }

    /** GET /users/{id} — leitura direta do H2 (sem SAGA) */
    @GetMapping("/{id}")
    public ResponseEntity<User> getUserById(@PathVariable String id) {
        return userH2DAO.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /** PUT /users/{id} — 1a perna SAGA (USER_UPDATED) via UserService */
    @PutMapping("/{id}")
    public ResponseEntity<User> updateUser(@PathVariable String id, @RequestBody User user) {
        log.info("[REST] PUT /users/{}", id);
        try {
            return ResponseEntity.ok(userService.updateUser(id, user));
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }

    /** DELETE /users/{id} — 1a perna SAGA (USER_DELETED) via UserService */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable String id) {
        log.info("[REST] DELETE /users/{}", id);
        try {
            userService.deleteUser(id);
            return ResponseEntity.noContent().build();
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }

    /** GET /users/outbox — monitoramento dos eventos da Outbox */
    @GetMapping("/outbox")
    public ResponseEntity<List<OutboxEvent>> getOutboxEvents() {
        return ResponseEntity.ok(outboxRepository.findAll());
    }
}
