package at.htl.textadventure.realtime;

/** Enqueue only: implementations must not perform socket writes on a transaction callback thread. */
public interface CommittedNotificationSink {
    void enqueue(CommittedNotification notification);
}
