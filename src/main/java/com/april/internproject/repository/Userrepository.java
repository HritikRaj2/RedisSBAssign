package com.april.internproject.repository;

import com.april.internproject.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.april.internproject.entity.User;

import java.util.Optional;

public interface Userrepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);
}
