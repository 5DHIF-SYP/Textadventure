package at.htl.textadventure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import javax.naming.InvalidNameException;
import javax.naming.ldap.LdapName;
import java.net.URI;

@ConfigurationProperties("app.school-ldap")
public record SchoolLdapProperties(@DefaultValue("") String server, @DefaultValue("") String domain,
                                   @DefaultValue("") String baseDn) {
    public SchoolLdapProperties {
        server = server.strip();
        domain = domain.strip();
        baseDn = baseDn.strip();
        if (!server.isEmpty() || !domain.isEmpty() || !baseDn.isEmpty()) {
            try {
                var endpoint = URI.create(server.contains("://") ? server : "ldaps://" + server);
                if (!"ldaps".equalsIgnoreCase(endpoint.getScheme()) || endpoint.getHost() == null
                        || endpoint.getUserInfo() != null || !endpoint.getPath().isEmpty()
                        || endpoint.getQuery() != null || endpoint.getFragment() != null
                        || endpoint.getPort() == 0 || endpoint.getPort() > 65535
                        || !domain.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,14}") || new LdapName(baseDn).isEmpty()) {
                    throw new IllegalArgumentException();
                }
                server = "ldaps://" + endpoint.getRawAuthority();
            } catch (IllegalArgumentException | InvalidNameException exception) {
                throw new IllegalArgumentException("School login requires an LDAPS host, a NetBIOS domain and a valid base DN.");
            }
        }
    }
}
