package at.htl.textadventure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import javax.naming.InvalidNameException;
import javax.naming.ldap.LdapName;
import java.net.URI;
import java.util.Locale;

@ConfigurationProperties("app.school-ldap")
public record SchoolLdapProperties(@DefaultValue("") String server, @DefaultValue("") String domain,
                                  @DefaultValue("") String baseDn, @DefaultValue("") String kerberosRealm) {
    public SchoolLdapProperties {
        server = server.strip();
        domain = domain.strip();
        baseDn = baseDn.strip();
        kerberosRealm = kerberosRealm.strip().toUpperCase(Locale.ROOT);
        if (!server.isEmpty() || !domain.isEmpty() || !baseDn.isEmpty() || !kerberosRealm.isEmpty()) {
            String scheme = kerberosRealm.isEmpty() ? "ldaps" : "ldap";
            try {
                var endpoint = URI.create(server.contains("://") ? server : scheme + "://" + server);
                if (!scheme.equalsIgnoreCase(endpoint.getScheme()) || endpoint.getHost() == null
                        || endpoint.getUserInfo() != null || !endpoint.getPath().isEmpty()
                        || endpoint.getQuery() != null || endpoint.getFragment() != null
                        || endpoint.getPort() == 0 || endpoint.getPort() > 65535
                        || !domain.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,14}") || new LdapName(baseDn).isEmpty()) {
                    throw new IllegalArgumentException();
                }
                if (!kerberosRealm.isEmpty() && (!isQualifiedDnsName(kerberosRealm) || !isQualifiedDnsName(endpoint.getHost()))) {
                    throw new IllegalArgumentException();
                }
                server = scheme + "://" + endpoint.getRawAuthority();
            } catch (IllegalArgumentException | InvalidNameException exception) {
                throw new IllegalArgumentException("School login requires a NetBIOS domain, a valid base DN and "
                        + "either an LDAPS host or an LDAP DNS hostname with a valid Kerberos realm.");
            }
        }
    }

    private static boolean isQualifiedDnsName(String value) {
        return value.length() <= 253
                && value.matches("(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z][A-Za-z0-9-]{0,62}");
    }
}
