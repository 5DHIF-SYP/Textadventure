package at.htl.textadventure.application.session;

import at.htl.textadventure.config.SchoolLdapProperties;
import org.junit.jupiter.api.Test;

import javax.naming.Context;
import javax.naming.NamingEnumeration;
import javax.naming.PartialResultException;
import javax.naming.directory.BasicAttributes;
import javax.naming.directory.InitialDirContext;
import javax.naming.directory.SearchControls;
import javax.naming.directory.SearchResult;
import javax.naming.ldap.LdapName;
import javax.security.auth.Subject;
import javax.security.auth.callback.Callback;
import javax.security.auth.callback.CallbackHandler;
import javax.security.auth.callback.PasswordCallback;
import javax.security.auth.kerberos.KerberosPrincipal;
import javax.security.auth.login.Configuration;
import javax.security.auth.login.FailedLoginException;
import javax.security.auth.login.LoginContext;
import javax.security.auth.login.LoginException;
import javax.security.sasl.Sasl;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalMatchers.aryEq;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ActiveDirectoryTest {
    @Test
    @SuppressWarnings("unchecked")
    void bindsOverLdapsAndUsesTheVerifiedAccountsGuid() throws Exception {
        String base = "DC=example,DC=test";
        var attributes = new BasicAttributes();
        attributes.put("objectGUID", new byte[16]);
        var account = new SearchResult("CN=Example", null, attributes);
        NamingEnumeration<SearchResult> results = mock(NamingEnumeration.class);
        when(results.hasMore()).thenReturn(true).thenThrow(new PartialResultException());
        when(results.next()).thenReturn(account);

        try (var connections = mockConstruction(InitialDirContext.class, (connection, construction) -> {
            var environment = (Map<String, String>) construction.arguments().getFirst();
            assertThat(environment).containsEntry(Context.PROVIDER_URL, "ldaps://directory.example.test")
                    .containsEntry(Context.SECURITY_PRINCIPAL, "SCHOOL\\student")
                    .containsEntry(Context.SECURITY_AUTHENTICATION, "simple")
                    .containsEntry(Context.REFERRAL, "ignore");
            when(connection.search(eq(new LdapName(base)), contains("sAMAccountName={0}"),
                    aryEq(new Object[]{"student"}), any(SearchControls.class))).thenReturn(results);
        })) {
            var directory = new ActiveDirectory(new SchoolLdapProperties("directory.example.test", "SCHOOL", base, ""));
            assertThat(directory.authenticate("student", "example-password"))
                    .isEqualTo("374708fff7719dd5979ec875d56cd2286f6d3cf7ec317a3b25632aab28ec37bb");
            verify(connections.constructed().getFirst()).close();
            verify(results).close();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void kerberosUsesTheUsersSubjectAndRequiresAnEncryptedGssapiConnection() throws Exception {
        var properties = new SchoolLdapProperties("directory.example.test", "SCHOOL", "DC=example,DC=test", "EXAMPLE.TEST");
        var subject = new Subject();
        subject.getPrincipals().add(new KerberosPrincipal("student@EXAMPLE.TEST"));
        var account = new SearchResult("CN=Example", null, new BasicAttributes("objectGUID", new byte[16]));
        NamingEnumeration<SearchResult> results = mock(NamingEnumeration.class);
        when(results.hasMore()).thenReturn(true, false);
        when(results.next()).thenReturn(account);

        try (var logins = mockConstruction(LoginContext.class, (login, construction) -> {
            var configuration = (Configuration) construction.arguments().get(3);
            var options = configuration.getAppConfigurationEntry("SchoolLogin")[0].getOptions();
            assertThat(options.get("principal")).isEqualTo("student@EXAMPLE.TEST");
            assertThat(options.get("useTicketCache")).isEqualTo("false");
            var callback = (CallbackHandler) construction.arguments().get(2);
            doAnswer(invocation -> {
                var prompt = new PasswordCallback("Password", false);
                callback.handle(new Callback[]{prompt});
                assertThat(prompt.getPassword()).containsExactly("test-password".toCharArray());
                prompt.clearPassword();
                return null;
            }).when(login).login();
            when(login.getSubject()).thenReturn(subject);
        }); var connections = mockConstruction(InitialDirContext.class, (connection, construction) -> {
            assertThat(Subject.current()).isSameAs(subject);
            var environment = (Map<String, String>) construction.arguments().getFirst();
            assertThat(environment).containsEntry(Context.PROVIDER_URL, "ldap://directory.example.test")
                    .containsEntry(Context.SECURITY_AUTHENTICATION, "GSSAPI")
                    .containsEntry(Sasl.QOP, "auth-conf")
                    .containsEntry(Sasl.SERVER_AUTH, "true")
                    .doesNotContainKeys(Context.SECURITY_PRINCIPAL, Context.SECURITY_CREDENTIALS);
            when(connection.search(eq(new LdapName(properties.baseDn())), contains("sAMAccountName={0}"),
                    aryEq(new Object[]{"student"}), any(SearchControls.class))).thenReturn(results);
        })) {
            assertThat(new ActiveDirectory(properties).authenticate("student", "test-password"))
                    .isEqualTo("374708fff7719dd5979ec875d56cd2286f6d3cf7ec317a3b25632aab28ec37bb");
            verify(connections.constructed().getFirst()).close();
            verify(logins.constructed().getFirst()).logout();
        }
    }

    @Test
    void kerberosDoesNotFallBackToABindWhenTicketRequestFails() {
        assertTicketFailure(new FailedLoginException(), SessionLoginException.Reason.INVALID_CREDENTIALS);
        assertTicketFailure(new LoginException(), SessionLoginException.Reason.SCHOOL_LOGIN_UNAVAILABLE);
    }

    @Test
    void kerberosDoesNotBindAsADifferentPrincipal() throws Exception {
        var properties = new SchoolLdapProperties("directory.example.test", "SCHOOL", "DC=example,DC=test", "EXAMPLE.TEST");
        var subject = new Subject();
        subject.getPrincipals().add(new KerberosPrincipal("another@EXAMPLE.TEST"));
        try (var logins = mockConstruction(LoginContext.class, (login, construction) ->
                when(login.getSubject()).thenReturn(subject));
             var connections = mockConstruction(InitialDirContext.class)) {
            assertThatThrownBy(() -> new ActiveDirectory(properties).authenticate("student", "test-password"))
                    .isInstanceOfSatisfying(SessionLoginException.class, error ->
                            assertThat(error.reason()).isEqualTo(SessionLoginException.Reason.SCHOOL_LOGIN_UNAVAILABLE));
            assertThat(connections.constructed()).isEmpty();
            verify(logins.constructed().getFirst()).logout();
        }
    }

    private void assertTicketFailure(LoginException failure, SessionLoginException.Reason reason) {
        var properties = new SchoolLdapProperties("directory.example.test", "SCHOOL", "DC=example,DC=test", "EXAMPLE.TEST");
        try (var logins = mockConstruction(LoginContext.class, (login, construction) -> doThrow(failure).when(login).login());
             var connections = mockConstruction(InitialDirContext.class)) {
            assertThatThrownBy(() -> new ActiveDirectory(properties).authenticate("student", "test-password"))
                    .isInstanceOfSatisfying(SessionLoginException.class, error -> assertThat(error.reason()).isEqualTo(reason));
            assertThat(logins.constructed()).hasSize(1);
            assertThat(connections.constructed()).isEmpty();
        }
    }
}
