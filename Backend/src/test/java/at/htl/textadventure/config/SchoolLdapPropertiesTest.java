package at.htl.textadventure.config;

import at.htl.textadventure.application.session.ActiveDirectory;
import at.htl.textadventure.application.session.SessionLoginException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SchoolLdapPropertiesTest {
    @Test
    void schoolLoginWithoutSettingsLeavesTheDirectoryUnavailable() {
        var directory = new ActiveDirectory(new SchoolLdapProperties("", "", "", ""));
        assertThatThrownBy(() -> directory.authenticate("student", "example-password"))
                .isInstanceOfSatisfying(SessionLoginException.class, error -> {
                    assertThat(error.reason()).isEqualTo(SessionLoginException.Reason.SCHOOL_LOGIN_UNAVAILABLE);
                    assertThat(error).hasMessage("SCHOOL_LOGIN_UNAVAILABLE").hasNoCause();
                });
    }

    @Test
    void hostnameUsesLdapsAndInsecureOrIncompleteConfigurationIsRejected() {
        var properties = new SchoolLdapProperties("directory.example.test", "SCHOOL", "DC=example,DC=test", "");
        assertThat(properties.server()).isEqualTo("ldaps://directory.example.test");
        assertThatThrownBy(() -> new SchoolLdapProperties("ldap://directory.example.test", "SCHOOL", "DC=example,DC=test", ""))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SchoolLdapProperties("directory.example.test", "", "", ""))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SchoolLdapProperties("directory.example.test", "SCHOOL", "this is not a DN", ""))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void kerberosRequiresADnsHostnameAndAnExplicitRealm() {
        var base = "DC=example,DC=test";
        var properties = new SchoolLdapProperties("directory.example.test", "SCHOOL", base, "example.test");
        assertThat(properties.server()).isEqualTo("ldap://directory.example.test");
        assertThat(properties.kerberosRealm()).isEqualTo("EXAMPLE.TEST");
        assertThatThrownBy(() -> new SchoolLdapProperties("192.0.2.1", "SCHOOL", base, "EXAMPLE.TEST"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SchoolLdapProperties("ldaps://directory.example.test", "SCHOOL", base, "EXAMPLE.TEST"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SchoolLdapProperties("directory.example.test", "SCHOOL", base, "malformed"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
