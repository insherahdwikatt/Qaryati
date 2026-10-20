package com.qaryati.user;

import java.util.Collection;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.User;

/** Session principal with immutable persisted identity; inherited credentials are erased by Spring. */
public final class AccountPrincipal extends User {
    private final Long accountId;
    public AccountPrincipal(Long accountId, String username, String hash, boolean enabled,
            Collection<? extends GrantedAuthority> authorities) {
        super(username, hash, enabled, true, true, true, authorities);
        this.accountId = accountId;
    }
    public Long getAccountId() { return accountId; }
}
