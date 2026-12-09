package at.htl.textadventure.realtime;

public class RealtimeCapacityException extends RuntimeException {
    public RealtimeCapacityException() { super("Live delivery capacity reached."); }
}
