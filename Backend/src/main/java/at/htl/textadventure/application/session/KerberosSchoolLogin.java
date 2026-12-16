package at.htl.textadventure.application.session;

import com.sun.security.auth.module.Krb5LoginModule;

import javax.security.auth.Subject;
import javax.security.auth.callback.PasswordCallback;
import javax.security.auth.callback.UnsupportedCallbackException;
import javax.security.auth.login.AppConfigurationEntry;
import javax.security.auth.login.Configuration;
import javax.security.auth.login.FailedLoginException;
import javax.security.auth.login.LoginContext;
import javax.security.auth.login.LoginException;
import java.util.Arrays;
import java.util.Map;
import java.util.regex.Pattern;

final class KerberosSchoolLogin {
    // The JDK's JAAS module wraps KDC rejections in LoginException with these Kerberos error codes.
    private static final Pattern REJECTED_ACCOUNT =
            Pattern.compile("^[^()]+ \\((6|18|23|24|31)\\)(?:$| - )");

    private KerberosSchoolLogin() { }

    static LoginContext login(String username, String realm, String password) throws LoginException {
        var entry = new AppConfigurationEntry(Krb5LoginModule.class.getName(),
                AppConfigurationEntry.LoginModuleControlFlag.REQUIRED,
                Map.of("principal", username + "@" + realm, "useTicketCache", "false",
                        "useKeyTab", "false", "storeKey", "false"));
        var configuration = new Configuration() {
            @Override
            public AppConfigurationEntry[] getAppConfigurationEntry(String name) {
                return new AppConfigurationEntry[]{entry};
            }
        };
        char[] secret = password.toCharArray();
        try {
            var context = new LoginContext("SchoolLogin", new Subject(), callbacks -> {
                for (var callback : callbacks) {
                    if (callback instanceof PasswordCallback prompt) {
                        prompt.setPassword(secret);
                    } else {
                        throw new UnsupportedCallbackException(callback);
                    }
                }
            }, configuration);
            context.login();
            return context;
        } finally {
            Arrays.fill(secret, '\0');
        }
    }

    static boolean isCredentialRejection(LoginException exception) {
        if (exception instanceof FailedLoginException) return true;
        var cause = exception.getCause();
        return cause != null && cause.getClass().getName().equals("sun.security.krb5.KrbException")
                && cause.getMessage() != null && REJECTED_ACCOUNT.matcher(cause.getMessage()).find();
    }
}
