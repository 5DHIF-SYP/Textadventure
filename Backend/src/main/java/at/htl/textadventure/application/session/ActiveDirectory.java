package at.htl.textadventure.application.session;

import at.htl.textadventure.config.SchoolLdapProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.naming.AuthenticationException;
import javax.naming.Context;
import javax.naming.NamingEnumeration;
import javax.naming.NamingException;
import javax.naming.PartialResultException;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import javax.naming.directory.SearchControls;
import javax.naming.ldap.LdapName;
import javax.security.auth.Subject;
import javax.security.auth.kerberos.KerberosPrincipal;
import javax.security.auth.login.LoginException;
import javax.security.sasl.Sasl;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Hashtable;
import java.util.HexFormat;
import java.util.concurrent.CompletionException;

import static at.htl.textadventure.application.session.SessionLoginException.Reason.*;

public class ActiveDirectory implements SchoolDirectory {
    private static final Logger LOG = LoggerFactory.getLogger(ActiveDirectory.class);
    private final SchoolLdapProperties properties;

    public ActiveDirectory(SchoolLdapProperties properties) {
        this.properties = properties;
    }

    @Override
    public String authenticate(String username, String password) {
        if (properties.server().isEmpty()) throw new SessionLoginException(SCHOOL_LOGIN_UNAVAILABLE);

        var settings = new Hashtable<String, String>();
        settings.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.ldap.LdapCtxFactory");
        settings.put(Context.PROVIDER_URL, properties.server());
        settings.put(Context.REFERRAL, "ignore");
        settings.put("com.sun.jndi.ldap.connect.timeout", "3000");
        settings.put("com.sun.jndi.ldap.read.timeout", "3000");
        settings.put("java.naming.ldap.attributes.binary", "objectGUID");

        try {
            if (properties.kerberosRealm().isEmpty()) {
                settings.put(Context.SECURITY_AUTHENTICATION, "simple");
                settings.put(Context.SECURITY_PRINCIPAL, properties.domain() + "\\" + username);
                settings.put(Context.SECURITY_CREDENTIALS, password);
                return bindAndLookup(settings, username);
            }
            settings.put(Context.SECURITY_AUTHENTICATION, "GSSAPI");
            settings.put(Sasl.QOP, "auth-conf");
            settings.put(Sasl.SERVER_AUTH, "true");
            return bindWithKerberos(settings, username, password);
        } catch (AuthenticationException exception) {
            if (!properties.kerberosRealm().isEmpty()) throw unavailable(exception);
            throw new SessionLoginException(INVALID_CREDENTIALS);
        } catch (NamingException exception) {
            throw unavailable(exception);
        } catch (LoginException exception) {
            if (KerberosSchoolLogin.isCredentialRejection(exception)) {
                throw new SessionLoginException(INVALID_CREDENTIALS);
            }
            throw unavailable(exception);
        }
    }

    private String bindWithKerberos(Hashtable<String, String> settings, String username, String password)
            throws LoginException, NamingException {
        var login = KerberosSchoolLogin.login(username, properties.kerberosRealm(), password);
        try {
            var subject = login.getSubject();
            String expectedPrincipal = username + "@" + properties.kerberosRealm();
            if (subject.getPrincipals(KerberosPrincipal.class).stream()
                    .noneMatch(principal -> principal.getName().equalsIgnoreCase(expectedPrincipal))) {
                throw new LoginException("Kerberos principal does not match the school account.");
            }
            return Subject.callAs(subject, () -> bindAndLookup(settings, username));
        } catch (CompletionException exception) {
            if (exception.getCause() instanceof NamingException naming) throw naming;
            if (exception.getCause() instanceof RuntimeException runtime) throw runtime;
            throw exception;
        } finally {
            login.logout();
        }
    }

    private String bindAndLookup(Hashtable<String, String> settings, String username) throws NamingException {
        DirContext connection = new InitialDirContext(settings);
        try {
            return lookupAccount(connection, username);
        } finally {
            connection.close();
        }
    }

    private SessionLoginException unavailable(Exception exception) {
        var cause = exception.getCause();
        LOG.warn("school_ldap.request_failed type={} causeType={}", exception.getClass().getSimpleName(),
                cause == null ? "none" : cause.getClass().getSimpleName());
        return new SessionLoginException(SCHOOL_LOGIN_UNAVAILABLE);
    }

    private String lookupAccount(DirContext connection, String username) throws NamingException {
        var controls = new SearchControls();
        controls.setSearchScope(SearchControls.SUBTREE_SCOPE);
        controls.setReturningAttributes(new String[]{"objectGUID"});
        controls.setTimeLimit(3000);
        controls.setCountLimit(2);
        var matches = connection.search(new LdapName(properties.baseDn()), "(&(objectClass=user)(objectCategory=person)(sAMAccountName={0}))",
                new Object[]{username}, controls);
        try {
            if (!matches.hasMore()) throw new SessionLoginException(INVALID_CREDENTIALS);
            var attribute = matches.next().getAttributes().get("objectGUID");
            if (hasAnotherAccount(matches) || attribute == null || !(attribute.get() instanceof byte[] guid) || guid.length != 16) {
                throw new SessionLoginException(SCHOOL_LOGIN_UNAVAILABLE);
            }
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(guid));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by Java.", exception);
        } finally {
            matches.close();
        }
    }

    private boolean hasAnotherAccount(NamingEnumeration<?> matches) throws NamingException {
        try {
            return matches.hasMore();
        } catch (PartialResultException referrals) {
            // AD can return child naming-context referrals after the local match.
            // The account was authenticated in this domain. Do not follow referrals.
            return false;
        }
    }
}
