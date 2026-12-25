package com.jobtrack.system.pojo.vo;

import com.jobtrack.system.pojo.dto.OAuthClientAppName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@Schema(description = "授权应用视图")
public class OAuthClientAppVO {

    private String id;

    private String businessId;

    private Boolean enabled;

    private List<OAuthClientAppName> names = new ArrayList<>();

    private List<String> redirectUris = new ArrayList<>();

    private List<String> scopes = new ArrayList<>();

    private Integer sortOrder;

    private String imageUrl;

    private String imageOriginalName;

    private String imageContentType;

    private Long imageSize;

    private String createdBy;

    private String updatedBy;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
