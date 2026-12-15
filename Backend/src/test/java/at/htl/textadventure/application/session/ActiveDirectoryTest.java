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
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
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
            var directory = new ActiveDirectory(new SchoolLdapProperties("directory.example.test", "SCHOOL", base));
            assertThat(directory.authenticate("student", "example-password"))
                    .isEqualTo("374708fff7719dd5979ec875d56cd2286f6d3cf7ec317a3b25632aab28ec37bb");
            verify(connections.constructed().getFirst()).close();
            verify(results).close();
        }
    }
}
