
package com.cardarena.cardarena.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class Room {

    private String roomId;
    private String roomCode;
    private String roomName;
    private String hostPlayerId;

    private int minPlayers = 2;
    private int maxPlayers = 4;

    private RoomStatus status;
    private List<Player> players;
    private Instant createdAt;

    // Constructor mặc định
    public Room() {
        this.roomId = UUID.randomUUID().toString();
        this.players = new ArrayList<>();
        this.status = RoomStatus.WAITING;
        this.createdAt = Instant.now();
    }

    // Constructor tạo phòng mới
    public Room(String roomName, Player host) {
        this();

        this.roomCode = UUID.randomUUID()
                .toString()
                .substring(0, 6)
                .toUpperCase();

        this.roomName = roomName;
        this.hostPlayerId = host.getPlayerId();

        this.players.add(host);
    }

    // Getters và Setters
    public String getRoomId() {
        return roomId;
    }

    public void setRoomId(String roomId) {
        this.roomId = roomId;
    }

    public String getRoomCode() {
        return roomCode;
    }

    public void setRoomCode(String roomCode) {
        this.roomCode = roomCode;
    }

    public String getRoomName() {
        return roomName;
    }

    public void setRoomName(String roomName) {
        this.roomName = roomName;
    }

    public String getHostPlayerId() {
        return hostPlayerId;
    }

    public void setHostPlayerId(String hostPlayerId) {
        this.hostPlayerId = hostPlayerId;
    }

    public int getMinPlayers() {
        return minPlayers;
    }

    public void setMinPlayers(int minPlayers) {
        this.minPlayers = minPlayers;
    }

    public int getMaxPlayers() {
        return maxPlayers;
    }

    public void setMaxPlayers(int maxPlayers) {
        this.maxPlayers = maxPlayers;
    }

    public RoomStatus getStatus() {
        return status;
    }

    public void setStatus(RoomStatus status) {
        this.status = status;
    }

    public List<Player> getPlayers() {
        return players;
    }

    public void setPlayers(List<Player> players) {
        this.players = players;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    // Lấy số lượng người chơi hiện tại
    public int getPlayerCount() {
        return players.size();
    }

    // Kiểm tra phòng còn chỗ không
    public boolean isFull() {
        return players.size() >= maxPlayers;
    }

    // Kiểm tra đủ người để bắt đầu chưa
    public boolean canStart() {
        return players.size() >= minPlayers
                && status == RoomStatus.WAITING;
    }
}
