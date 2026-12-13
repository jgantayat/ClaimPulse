package com.claimpulse.user.dev;

import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import com.claimpulse.user.account.Role;
import com.claimpulse.user.account.RoleRepository;
import com.claimpulse.user.account.User;
import com.claimpulse.user.account.UserRepository;
import com.claimpulse.user.auth.RefreshTokenRepository;

import org.springframework.transaction.annotation.Transactional;



@Component
@Profile("dev")
class DevStartupReport implements ApplicationRunner{

    private static final Logger log = LoggerFactory.getLogger(DevStartupReport.class);

    private final RoleRepository roles;
    private final UserRepository users;
    private final RefreshTokenRepository tokens;
    private final String probeEmail;


    DevStartupReport(RoleRepository roles,
                     UserRepository users,
                     RefreshTokenRepository tokens,
                     @Value("${claimpulse.dev.probe-email}") String probeEmail) {
        this.roles = roles;
        this.users = users;
        this.tokens = tokens;
        this.probeEmail = probeEmail;
    }


    @Override
    @Transactional(readOnly= true)
    public void run(ApplicationArguments args)  {
        String roleNames = roles.findAll(Sort.by("id")).stream()
                                .map(r -> r.getName().name())
                                .collect(Collectors.joining(","));
        log.info("[dev-report] roles={}", roleNames);
        log.info("[dev-report] users={} refreshTokens={}", users.count(), tokens.count());

        users.findWithRolesByEmail(User.normalizeEmail(probeEmail)).ifPresentOrElse(
                u -> log.info("[dev-report] probe {} → roles={} version={}",
                        u.getEmail(),
                        u.getRoles().stream().map(Role::getName).sorted().toList(),
                        u.getVersion()),
                () -> log.info("[dev-report] probe {} → not found", probeEmail));

    }

}
