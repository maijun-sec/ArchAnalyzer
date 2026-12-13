package com.example.app;

/**
 * An interface that nothing in the project uses.
 *
 * <p>It is the textbook Underutilized Interface: an abstraction was put in place
 * before anything needed it.
 */
public interface Notifier {

    void notify(String message);

    void notifyAll(String message);
}