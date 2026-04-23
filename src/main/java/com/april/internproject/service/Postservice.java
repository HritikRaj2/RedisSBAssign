package com.april.internproject.service;


import com.april.internproject.dto.Createpostrequest;
import com.april.internproject.dto.Likepostrequest;
import com.april.internproject.entity.Post;
import com.april.internproject.entity.User;
import com.april.internproject.repository.Botrepository;
import com.april.internproject.repository.Postrepository;
import com.april.internproject.repository.Userrepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;


@Service
@Slf4j
@RequiredArgsConstructor
public class Postservice {

    private final Postrepository postRepository;
    private final Userrepository userRepository;
    private final Botrepository botRepository;
    private final Viralityservice viralityService;


    @Transactional
    public Post createPost(Createpostrequest request) {
        log.info("Creating post by {} {}", request.getAuthorType(), request.getAuthorId());

        // Validate author exists
        validateAuthor(request.getAuthorId(), request.getAuthorType());

        Post post = Post.builder()
                .authorId(request.getAuthorId())
                .authorType(request.getAuthorType())
                .content(request.getContent())
                .createdAt(System.currentTimeMillis())
                .build();

        Post savedPost = postRepository.save(post);
        log.info("Post created with ID: {}", savedPost.getId());

        return savedPost;
    }


    @Transactional
    public void likePost(Long postId, Likepostrequest request) {
        log.info("User {} liking post {}", request.getUserId(), postId);

        // Validate post exists
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Post not found with ID: " + postId
                ));

        // Validate user exists
        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "User not found with ID: " + request.getUserId()
                ));

        // Update virality score in Redis (+20 points for human like)
        viralityService.incrementViralityForHumanLike(postId);

        log.info("Post {} liked by user {}. New virality score: {}",
                postId, request.getUserId(), viralityService.getViralityScore(postId));
    }

    /**
     * Get a post by ID
     */
    public Post getPost(Long postId) {
        return postRepository.findById(postId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Post not found with ID: " + postId
                ));
    }

    /**
     * Validate that the author exists in the database
     */
    private void validateAuthor(Long authorId, Post.AuthorType authorType) {
        if (authorType == Post.AuthorType.USER) {
            userRepository.findById(authorId)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "User not found with ID: " + authorId
                    ));
        } else {
            botRepository.findById(authorId)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "Bot not found with ID: " + authorId
                    ));
        }
    }
}
