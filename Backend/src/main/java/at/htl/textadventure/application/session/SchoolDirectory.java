package at.htl.textadventure.application.session;

/** Verifies a school account and returns its stable, app-local account key. */
public interface SchoolDirectory {
    String authenticate(String username, String password);
}
