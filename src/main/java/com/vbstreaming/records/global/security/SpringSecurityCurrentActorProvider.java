package com.vbstreaming.records.global.security;

import com.vbstreaming.records.domain.auth.model.CurrentActor;
import com.vbstreaming.records.domain.auth.repository.CurrentActorProvider;
import com.vbstreaming.records.global.exception.ApplicationException;
import com.vbstreaming.records.global.exception.status.CommonStatusCode;
import com.vbstreaming.records.global.security.jwt.JwtPrincipal;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class SpringSecurityCurrentActorProvider implements CurrentActorProvider {
    @Override
    public CurrentActor getCurrentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw ApplicationException.of(CommonStatusCode.UNAUTHORIZED);
        }
        if (!(authentication.getPrincipal() instanceof JwtPrincipal principal)) {
            throw new IllegalStateException("지원하지 않는 인증 Principal 타입입니다: "
                    + authentication.getPrincipal().getClass().getName());
        }
        return new CurrentActor(principal.userId());
    }
}
