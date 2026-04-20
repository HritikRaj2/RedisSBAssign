package com.april.internproject.repository;

import com.april.internproject.entity.Post;
import org.springframework.data.jpa.repository.JpaRepository;

public interface Postrepository extends JpaRepository<Post, Long> {

}
