package com.april.internproject.dto;

import com.april.internproject.entity.Post;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;


@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Createcommentrequest {

    @NotNull(message = "Author ID is required")
    private Long authorId;

    @NotNull(message = "Author type is required")
    private Post.AuthorType authorType;

    @NotBlank(message = "Content cannot be empty")
    private String content;

    private Long parentCommentId;
}
