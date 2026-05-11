package com.dac.user;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Documento MongoDB que espelha o User do banco relacional (H2).
 * Mantém os mesmos campos para garantir consistência entre os dois bancos
 * após a conclusão bem-sucedida do SAGA.
 */
@Document(collection = "users")
public class UserMongo {

    @Id
    private String id;

    private String name;

    private String email;

    public UserMongo() {}

    public UserMongo(String id, String name, String email) {
        this.id = id;
        this.name = name;
        this.email = email;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }
}
