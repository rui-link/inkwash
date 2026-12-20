/*
 * This file is part of Inkwash.
 * Copyright (C) 2026 ruilink team.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package top.ruilink.inkwash.system.service.impl;

import java.security.SecureRandom;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import lombok.extern.slf4j.Slf4j;
import top.ruilink.inkwash.base.enums.AuthType;
import top.ruilink.inkwash.base.enums.IdentityType;
import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.base.provider.TokenRevocationProvider;
import top.ruilink.inkwash.base.support.mail.MailSendPolicy;
import top.ruilink.inkwash.base.support.mail.MailSendResult;
import top.ruilink.inkwash.base.support.mail.MailSenderProvider;
import top.ruilink.inkwash.base.support.crypto.CryptoUtil;
import top.ruilink.inkwash.base.support.mask.MaskUtil;
import top.ruilink.inkwash.system.api.view.ResetPasswordView;
import top.ruilink.inkwash.system.domain.SysAccount;
import top.ruilink.inkwash.system.domain.SysIdentity;
import top.ruilink.inkwash.system.domain.SysUser;
import top.ruilink.inkwash.system.domain.credential.PasswordCredential;
import top.ruilink.inkwash.system.domain.credential.PasswordStatus;
import top.ruilink.inkwash.system.enums.UserStatus;
import top.ruilink.inkwash.system.mapper.AccountMapper;
import top.ruilink.inkwash.system.mapper.UserMapper;
import top.ruilink.inkwash.system.service.IdentityService;
import top.ruilink.inkwash.system.service.PasswordResetService;

/**
 * Administrative password reset implementation.
 *
 * <p>
 * The plaintext password never leaves this class: it is mailed first, and only
 * after a successful send does a dedicated transaction persist the new
 * credential. The user's tokens are revoked after that transaction commits, so
 * a rollback leaves the old password usable.
 * </p>
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Slf4j
@Service
public class PasswordResetServiceImpl implements PasswordResetService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserMapper userMapper;
    private final AccountMapper accountMapper;
    private final IdentityService identityService;
    private final MailSenderProvider mailSenderProvider;
    private final TokenRevocationProvider tokenRevocationProvider;
    /**
     * 写库段落的事务边界由它显式划定：发信必须在事务之外，因此整个方法不能挂
     * {@code @Transactional}。
     */
    private final TransactionTemplate transactionTemplate;
    private final CryptoUtil cryptoUtil;

    public PasswordResetServiceImpl(UserMapper userMapper, AccountMapper accountMapper, IdentityService identityService,
        MailSenderProvider mailSenderProvider, TokenRevocationProvider tokenRevocationProvider,
        TransactionTemplate transactionTemplate, CryptoUtil cryptoUtil) {
        this.userMapper = userMapper;
        this.accountMapper = accountMapper;
        this.identityService = identityService;
        this.mailSenderProvider = mailSenderProvider;
        this.tokenRevocationProvider = tokenRevocationProvider;
        this.transactionTemplate = transactionTemplate;
        this.cryptoUtil = cryptoUtil;
    }

    @Override
    public ResetPasswordView resetPassword(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException("error.user.not_found");
        }
        if (UserStatus.DELETED.equals(user.getStatus())) {
            throw new BusinessException("error.user.deleted");
        }

        // 明文密码不出网：先确认邮箱可送达，生成密码→发送，成功后才落库并吊销旧令牌。
        // 这里刻意"先发信、后写库"：写库失败时旧密码仍然有效，用户不会被锁死；
        if (!StringUtils.hasText(user.getEmail())) {
            throw new BusinessException("error.user.no_email");
        }

        String newPassword = generateRandomPassword();
        String encryptedPassword = cryptoUtil.bcryptEncrypt(newPassword);

        // The mail body carries the one-time password, but the sending implementation
        // only records recipient and subject, never logging or storing it
        MailSendResult mailResult = mailSenderProvider.send(user.getEmail(), "密码重置通知",
            "您的登录密码已被管理员重置，本次新密码为：" + newPassword + "。请登录后立即修改密码。");
        if (!MailSendPolicy.isDelivered(mailResult)) {
            // 邮件送不出意味着临时密码无处可读，此时绝不能落库（否则该用户会被锁死）。
            // 用真实的投递结果报错：用户明明绑定了邮箱，不能误报为 error.user.no_email。
            throw new BusinessException("error.mail.send_failed");
        }

        transactionTemplate.executeWithoutResult(_ -> persistPasswordAccount(user, userId, encryptedPassword));

        // 旧密码可能仍在其它设备生效：全量吊销该用户的所有登录令牌（P2-8）。
        // 放在提交之后——回滚时不应让旧会话先失效。
        tokenRevocationProvider.revokeAllForUser(userId);

        log.info("重置密码成功, userId={}, email={}", userId, MaskUtil.maskEmail(user.getEmail()));

        ResetPasswordView view = new ResetPasswordView();
        view.setUserId(userId);
        view.setEmail(user.getEmail());
        view.setEmailSent(true);
        return view;
    }

    /**
     * 重置密码的写库段落，由 {@link TransactionTemplate} 包成一个独立事务：创建
     * 缺失的密码账号或覆盖已有凭据。
     */
    private void persistPasswordAccount(SysUser user, Long userId, String encryptedPassword) {
        SysAccount passwordAccount = accountMapper.selectByUserId(userId).stream()
            .filter(a -> AuthType.PASSWORD.equals(a.getAuthType())).findFirst().orElse(null);
        if (passwordAccount == null) {
            // Created when the account has no password: the phone claim is preferred,
            // falling back to the user ID
            SysIdentity phoneClaim = StringUtils.hasText(user.getPhone())
                ? identityService.findByTypeValue(IdentityType.PHONE, user.getPhone())
                : null;
            String identity = phoneClaim != null ? phoneClaim.getIdentityValue() : "user_" + userId;
            passwordAccount = new SysAccount();
            passwordAccount.setUserId(user.getId());
            passwordAccount.setIdentity(identity);
            passwordAccount.setAuthType(AuthType.PASSWORD);
            passwordAccount.setCredential(new PasswordCredential(encryptedPassword));
            passwordAccount.setStatus(PasswordStatus.ENABLE.getCode());
            accountMapper.create(passwordAccount);
        } else {
            passwordAccount.setCredential(new PasswordCredential(encryptedPassword));
            passwordAccount.setStatus(PasswordStatus.ENABLE.getCode());
            accountMapper.update(passwordAccount);
        }
    }

    private String generateRandomPassword() {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!@#$%";
        StringBuilder sb = new StringBuilder(12);
        for (int i = 0; i < 12; i++) {
            sb.append(chars.charAt(SECURE_RANDOM.nextInt(chars.length())));
        }
        return sb.toString();
    }
}
