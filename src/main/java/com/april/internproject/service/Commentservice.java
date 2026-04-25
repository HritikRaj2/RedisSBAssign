package com.april.internproject.service;


import com.april.internproject.dto.Createcommentrequest;
import com.april.internproject.entity.Comment;
import com.april.internproject.entity.Post;
import com.april.internproject.repository.Botrepository;
import com.april.internproject.repository.Commentrepository;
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
public class Commentservice {

    private final Commentrepository commentRepository;
    private final Postrepository postRepository;
    private final Userrepository userRepository;
    private final Botrepository botRepository;
    private final Viralityservice viralityService;
    private final Notificationservice notificationService;


    @Transactional
    public Comment addComment(Long postId, Createcommentrequest request) {
        log.info("Adding comment by {} {} to post {}",
                request.getAuthorType(), request.getAuthorId(), postId);


        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Post not found with ID: " + postId
                ));


        validateAuthor(request.getAuthorId(), request.getAuthorType());


        int depthLevel = calculateDepthLevel(request.getParentCommentId());


        if (request.getAuthorType() == Post.AuthorType.BOT) {

            Long humanAuthorId = post.getAuthorType() == Post.AuthorType.USER ?
                    post.getAuthorId() : null;


            viralityService.checkBotCommentGuardrails(
                    postId,
                    request.getAuthorId(),
                    humanAuthorId,
                    depthLevel
            );
        }


        Comment comment = Comment.builder()
                .postId(postId)
                .parentCommentId(request.getParentCommentId())
                .authorId(request.getAuthorId())
                .authorType(request.getAuthorType())
                .content(request.getContent())
                .depthLevel(depthLevel)
                .createdAt(System.currentTimeMillis())
                .build();

        Comment savedComment = commentRepository.save(comment);
        log.info("Comment created with ID: {} at depth level {}",
                savedComment.getId(), depthLevel);


        if (request.getAuthorType() == Post.AuthorType.BOT) {
            viralityService.incrementViralityForBotReply(postId);
        } else {
            viralityService.incrementViralityForHumanComment(postId);
        }


        if (request.getAuthorType() == Post.AuthorType.BOT &&
                post.getAuthorType() == Post.AuthorType.USER) {

            String botName = botRepository.findById(request.getAuthorId())
                    .map(bot -> bot.getName())
                    .orElse("Unknown Bot");

            notificationService.notifyUserOfBotInteraction(
                    post.getAuthorId(),
                    botName,
                    "replied to your post"
            );
        }

        log.info("Comment processed successfully. Virality score: {}",
                viralityService.getViralityScore(postId));

        return savedComment;
    }


    private int calculateDepthLevel(Long parentCommentId) {
        if (parentCommentId == null) {
            return 0;
        }

        Comment parentComment = commentRepository.findById(parentCommentId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Parent comment not found with ID: " + parentCommentId
                ));

        return parentComment.getDepthLevel() + 1;
    }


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
