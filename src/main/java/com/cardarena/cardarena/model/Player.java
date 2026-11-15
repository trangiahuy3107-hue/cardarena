
package com.cardarena.cardarena.model;

import java.time.Instant;
import java.util.UUID;

public class Player {

    private String playerId;
    private String username;
    private boolean ready;
    private boolean connected;
    private boolean active;
    private Instant joinedAt;

    public Player() {
    }

    public Player(String username) {
        this.playerId = UUID.randomUUID().toString();
        this.username = username;
        this.ready = false;
        this.connected = true;
        this.active = true;
        this.joinedAt = Instant.now();
    }

    public String getPlayerId() {
        return playerId;
    }

    public void setPlayerId(String playerId) {
        this.playerId = playerId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public boolean isReady() {
        return ready;
    }

    public void setReady(boolean ready) {
        this.ready = ready;
    }

    public boolean isConnected() {
        return connected;
    }

    public void setConnected(boolean connected) {
        this.connected = connected;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Instant getJoinedAt() {
        return joinedAt;
    }

    public void setJoinedAt(Instant joinedAt) {
        this.joinedAt = joinedAt;
    }
}
