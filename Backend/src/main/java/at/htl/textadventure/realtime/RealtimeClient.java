package at.htl.textadventure.realtime;

import java.io.IOException;

/** Transport output boundary; clients cannot use it to choose an audience or publish changes. */
public interface RealtimeClient {
    void send(RealtimeEnvelope envelope) throws IOException;
    void heartbeat() throws IOException;
    void close();
}
