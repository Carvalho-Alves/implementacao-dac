package com.dac.user;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserMongoDAO extends MongoRepository<UserMongo, String> {
}
