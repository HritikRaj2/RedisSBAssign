package com.april.internproject.repository;


import com.april.internproject.entity.Comment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface Commentrepository extends JpaRepository<Comment, Long> {
    @Query("SELECT COUNT(c) FROM Comment c WHERE c.postId = :postId AND c.authorType = 'BOT'")
    long countBotCommentsByPostId(Long postId);
}
