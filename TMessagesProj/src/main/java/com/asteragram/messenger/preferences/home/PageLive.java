package com.asteragram.messenger.preferences.home;

/** A part of a page that moves by itself. The page says when it is seen: nothing moves off the screen. */
public interface PageLive {

    void setRunning(boolean running);

    void setColors(HomeColors colors);
}
