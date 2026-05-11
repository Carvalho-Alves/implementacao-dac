package com.dac.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserH2DAO extends JpaRepository<User, String> {
}
