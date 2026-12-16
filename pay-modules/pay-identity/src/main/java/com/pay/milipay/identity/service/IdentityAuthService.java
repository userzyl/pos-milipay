package com.pay.milipay.identity.service;

import com.pay.milipay.identity.*;
import com.pay.milipay.contracts.identity.AuthUser;
import com.pay.milipay.contracts.identity.Entry;
import com.pay.milipay.contracts.identity.IdentityApi;
import com.pay.milipay.contracts.identity.MeView;
import com.pay.milipay.contracts.identity.SessionCommand;
import java.time.Instant;
import java.util.List;

public interface IdentityAuthService extends IdentityApi {

    public AuthUser authenticate(String tenantCode, String loginName, String rawPassword, Entry entry);
    public void openSession(SessionCommand command);
    public void revokeSession(String sessionId, String reason);
    public boolean sessionActive(String sessionId, String tokenHash, int tokenVersion);
    public void refreshSession(String sessionId, String newTokenHash, Instant expireAt);
    public MeView me(String userNo);
    public int tokenVersion(String userNo);
    public boolean tenantActive(String tenantId);
    public void recordLogin(String userNo, String tenantId, String entry, String loginType, boolean success, String failReason, String ip, String userAgent);
    public void changePassword(String userNo, String oldPassword, String newPassword);
    public boolean verifyPassword(String userNo, String rawPassword);
    public java.util.List<String> rolesOf(String tenantId, String userNo);
}
