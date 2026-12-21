package com.tutorbase.identity;

import java.net.URI;
import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 教师接入令牌管理：仅网页会话（管理员本人）可调用；令牌自身访问会被过滤器拒绝。 */
@RestController
@RequestMapping("/api/v1/admin/api-tokens")
final class AdminApiTokenController {
    private final ApiTokenService tokens;

    AdminApiTokenController(ApiTokenService tokens) {
        this.tokens = tokens;
    }

    @GetMapping
    ResponseEntity<TokenListResponse> list(@AuthenticationPrincipal AccountPrincipal principal) {
        List<TokenSummaryResponse> items = tokens.list(principal.accountId()).stream()
                .map(TokenSummaryResponse::from)
                .toList();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new TokenListResponse(items));
    }

    @PostMapping
    ResponseEntity<CreatedTokenResponse> create(
            @AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody CreateTokenRequest request) {
        ApiTokenService.Created created = tokens.create(
                principal.accountId(), request.name(), request.expiresInDays());
        return ResponseEntity.created(URI.create("/api/v1/admin/api-tokens/" + created.id()))
                .cacheControl(CacheControl.noStore())
                .body(CreatedTokenResponse.from(created));
    }

    @DeleteMapping("/{tokenId}")
    ResponseEntity<Void> revoke(
            @AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable @Positive long tokenId) {
        tokens.revoke(principal.accountId(), tokenId);
        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    record CreateTokenRequest(
            @NotBlank @Size(max = ApiTokenService.NAME_MAX_LENGTH) String name,
            @Min(1) @Max(ApiTokenService.MAX_EXPIRY_DAYS) Integer expiresInDays) {
    }

    record CreatedTokenResponse(
            long id,
            String name,
            String token,
            String hint,
            List<String> scopes,
            Instant expiresAt,
            Instant createdAt) {
        static CreatedTokenResponse from(ApiTokenService.Created created) {
            return new CreatedTokenResponse(created.id(), created.name(), created.token(), created.hint(),
                    created.scopes(), created.expiresAt(), created.createdAt());
        }
    }

    record TokenSummaryResponse(
            long id,
            String name,
            String hint,
            List<String> scopes,
            Instant createdAt,
            Instant expiresAt,
            Instant lastUsedAt,
            Instant revokedAt,
            String status) {
        static TokenSummaryResponse from(ApiTokenService.Summary summary) {
            return new TokenSummaryResponse(summary.id(), summary.name(), summary.hint(), summary.scopes(),
                    summary.createdAt(), summary.expiresAt(), summary.lastUsedAt(), summary.revokedAt(),
                    summary.status());
        }
    }

    record TokenListResponse(List<TokenSummaryResponse> items) {
    }
}