
package com.cardarena.cardarena.service;

import com.cardarena.cardarena.model.Player;
import com.cardarena.cardarena.model.Room;
import com.cardarena.cardarena.model.RoomStatus;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RoomService {

    private final Map<String, Room> rooms = new ConcurrentHashMap<>();

    // 1. Tạo phòng mới
    public synchronized Room createRoom(
            String roomName,
            String hostUsername
    ) {
        if (roomName == null || roomName.isBlank()) {
            throw new IllegalArgumentException(
                    "Tên phòng không được để trống!"
            );
        }

        if (hostUsername == null || hostUsername.isBlank()) {
            throw new IllegalArgumentException(
                    "Tên người chơi không được để trống!"
            );
        }

        Player host = new Player(hostUsername.trim());
        Room room = new Room(roomName.trim(), host);

        while (findRoomByCode(room.getRoomCode()) != null) {
            room.setRoomCode(
                    UUID.randomUUID()
                            .toString()
                            .substring(0, 6)
                            .toUpperCase()
            );
        }

        rooms.put(room.getRoomId(), room);
        return room;
    }

    // 2. Lấy danh sách phòng
    public List<Room> getAllRooms() {
        return new ArrayList<>(rooms.values());
    }

    // 3. Tìm phòng theo ID
    public Room getRoomById(String roomId) {
        Room room = rooms.get(roomId);

        if (room == null) {
            throw new IllegalArgumentException(
                    "Không tìm thấy phòng!"
            );
        }

        return room;
    }

    // 4. Tìm phòng theo mã phòng
    public Room findRoomByCode(String roomCode) {
        if (roomCode == null) {
            return null;
        }

        return rooms.values().stream()
                .filter(room ->
                        room.getRoomCode().equalsIgnoreCase(roomCode))
                .findFirst()
                .orElse(null);
    }

    // 5. Tham gia phòng
    public synchronized Player joinRoom(
            String roomCode,
            String username
    ) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException(
                    "Tên người chơi không hợp lệ!"
            );
        }

        Room room = findRoomByCode(roomCode);

        if (room == null) {
            throw new IllegalArgumentException(
                    "Mã phòng không tồn tại!"
            );
        }

        if (room.getStatus() != RoomStatus.WAITING) {
            throw new IllegalArgumentException(
                    "Phòng không còn ở trạng thái chờ!"
            );
        }

        if (room.isFull()) {
            throw new IllegalArgumentException(
                    "Phòng đã đủ 4 người!"
            );
        }

        Player player = new Player(username.trim());
        room.getPlayers().add(player);

        return player;
    }

    // 6. Rời phòng hoặc rời trận
    public synchronized void leaveRoom(
            String roomId,
            String playerId
    ) {
        Room room = getRoomById(roomId);

        Player player = room.getPlayers().stream()
                .filter(p -> p.getPlayerId().equals(playerId))
                .findFirst()
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Người chơi không tồn tại trong phòng!"
                        )
                );

        if (room.getStatus() == RoomStatus.PLAYING) {
            if (!player.isActive()) {
                throw new IllegalArgumentException(
                        "Người chơi đã rời trận đấu!"
                );
            }

            player.setActive(false);
            player.setConnected(false);
            player.setReady(false);

            if (playerId.equals(room.getHostPlayerId())) {
                room.getPlayers().stream()
                        .filter(Player::isActive)
                        .findFirst()
                        .ifPresentOrElse(
                                nextHost -> room.setHostPlayerId(
                                        nextHost.getPlayerId()
                                ),
                                () -> room.setStatus(RoomStatus.FINISHED)
                        );
            }

            boolean hasActivePlayer = room.getPlayers().stream()
                    .anyMatch(Player::isActive);

            if (!hasActivePlayer) {
                room.setStatus(RoomStatus.FINISHED);
            }

            return;
        }

        room.getPlayers().remove(player);

        if (room.getPlayers().isEmpty()) {
            rooms.remove(roomId);
            return;
        }

        if (playerId.equals(room.getHostPlayerId())) {
            room.setHostPlayerId(
                    room.getPlayers().get(0).getPlayerId()
            );
        }
    }

    // 7. Đánh dấu người chơi sẵn sàng
    public synchronized void setPlayerReady(
            String roomId,
            String playerId,
            boolean ready
    ) {
        Room room = getRoomById(roomId);

        Player player = room.getPlayers().stream()
                .filter(p -> p.getPlayerId().equals(playerId))
                .findFirst()
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Không tìm thấy người chơi!"
                        )
                );

        if (room.getStatus() != RoomStatus.WAITING) {
            throw new IllegalArgumentException(
                    "Không thể thay đổi trạng thái sẵn sàng khi trận đấu đang diễn ra!"
            );
        }

        if (!player.isActive()) {
            throw new IllegalArgumentException(
                    "Người chơi không còn hoạt động trong phòng!"
            );
        }

        player.setReady(ready);
    }

    // 8. Kiểm tra điều kiện bắt đầu game
    public boolean canStartGame(String roomId) {
        Room room = getRoomById(roomId);

        return room.canStart()
                && room.getPlayers().stream()
                        .filter(Player::isActive)
                        .allMatch(Player::isReady);
    }

    // 9. Bắt đầu game
    public synchronized void startGame(
            String roomId,
            String playerId
    ) {
        Room room = getRoomById(roomId);

        if (!room.getHostPlayerId().equals(playerId)) {
            throw new IllegalArgumentException(
                    "Chỉ chủ phòng mới được bắt đầu trò chơi!"
            );
        }

        if (room.getStatus() != RoomStatus.WAITING) {
            throw new IllegalArgumentException(
                    "Phòng không ở trạng thái chờ!"
            );
        }

        if (!canStartGame(roomId)) {
            throw new IllegalArgumentException(
                    "Chưa đủ người chơi hoặc còn người chưa sẵn sàng!"
            );
        }

        room.setStatus(RoomStatus.PLAYING);
    }

    // 10. Cập nhật trạng thái kết nối
    public synchronized void setPlayerConnected(
            String roomId,
            String playerId,
            boolean connected
    ) {
        Room room = getRoomById(roomId);

        Player player = room.getPlayers().stream()
                .filter(p -> p.getPlayerId().equals(playerId))
                .findFirst()
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Người chơi không tồn tại trong phòng!"
                        )
                );

        player.setConnected(connected);
    }

    // 11. Đặt lại phòng sau khi ván UNO kết thúc
    public synchronized Room resetRoom(
            String roomId,
            String playerId
    ) {
        Room room = getRoomById(roomId);

        if (room.getStatus() != RoomStatus.FINISHED) {
            throw new IllegalArgumentException(
                    "Chỉ có thể chơi lại khi ván đấu đã kết thúc!"
            );
        }

        Player requester = room.getPlayers().stream()
                .filter(p -> p.getPlayerId().equals(playerId))
                .findFirst()
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Người chơi không tồn tại trong phòng!"
                        )
                );

        if (!requester.isActive()) {
            throw new IllegalArgumentException(
                    "Bạn không còn hoạt động trong phòng!"
            );
        }

        // Giữ nguyên phòng, mã phòng, chủ phòng và danh sách người chơi.
        // Khôi phục người chơi để tất cả có thể tham gia ván mới.
        for (Player player : room.getPlayers()) {
            player.setActive(true);
            player.setReady(false);
        }

        room.setStatus(RoomStatus.WAITING);

        return room;
    }
}
