package com.april.internproject.repository;


import com.april.internproject.entity.Bot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface Botrepository extends JpaRepository<Bot ,Long> {
}
