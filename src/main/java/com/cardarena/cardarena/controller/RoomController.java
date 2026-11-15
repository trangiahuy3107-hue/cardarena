
package com.cardarena.cardarena.controller;

import com.cardarena.cardarena.model.Player;
import com.cardarena.cardarena.model.Room;
import com.cardarena.cardarena.service.RoomService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private final RoomService roomService;

    // Inject RoomService
    public RoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    // 1. Tạo phòng
    @PostMapping
    public ResponseEntity<Room> createRoom(
            @RequestBody CreateRoomRequest request) {

        Room room = roomService.createRoom(
            request.roomName(),
            request.username()
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(room);
    }

    // 2. Lấy danh sách phòng
    @GetMapping
    public ResponseEntity<?> getAllRooms() {
        return ResponseEntity.ok(roomService.getAllRooms());
    }

    // 3. Xem thông tin phòng theo mã
    @GetMapping("/{roomCode}")
    public ResponseEntity<?> getRoom(@PathVariable String roomCode) {

        Room room = roomService.findRoomByCode(roomCode);

        if (room == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "Không tìm thấy phòng!"));
        }

        return ResponseEntity.ok(room);
    }

    // 4. Tham gia phòng
    @PostMapping("/{roomCode}/join")
    public ResponseEntity<Player> joinRoom(
            @PathVariable String roomCode,
            @RequestBody JoinRoomRequest request) {

        Player player = roomService.joinRoom(
            roomCode,
            request.username()
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(player);
    }

    // 5. Rời phòng
    @PostMapping("/{roomId}/leave")
    public ResponseEntity<?> leaveRoom(
            @PathVariable String roomId,
            @RequestBody LeaveRoomRequest request) {

        roomService.leaveRoom(roomId, request.playerId());

        return ResponseEntity.ok(
            Map.of("message", "Đã rời phòng thành công!")
        );
    }

    // 6. Cập nhật trạng thái sẵn sàng
    @PostMapping("/{roomId}/ready")
    public ResponseEntity<?> setReady(
            @PathVariable String roomId,
            @RequestBody ReadyRequest request) {

        roomService.setPlayerReady(
            roomId,
            request.playerId(),
            request.ready()
        );

        return ResponseEntity.ok(
            Map.of("message", "Đã cập nhật trạng thái sẵn sàng!")
        );
    }

    // 7. Bắt đầu game
    @PostMapping("/{roomId}/start")
    public ResponseEntity<?> startGame(
            @PathVariable String roomId,
            @RequestBody StartGameRequest request) {

        roomService.startGame(roomId, request.playerId());

        return ResponseEntity.ok(
            Map.of("message", "Trò chơi đã bắt đầu!")
        );
    }

    // Xử lý lỗi đầu vào từ Service
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> handleBadRequest(
            IllegalArgumentException exception) {

        return ResponseEntity.badRequest().body(
            Map.of("error", exception.getMessage())
        );
    }

    // Các cấu trúc dữ liệu nhận từ Frontend
    public record CreateRoomRequest(
        String roomName,
        String username
    ) {}

    public record JoinRoomRequest(
        String username
    ) {}

    public record LeaveRoomRequest(
        String playerId
    ) {}

    public record ReadyRequest(
        String playerId,
        boolean ready
    ) {}

    public record StartGameRequest(String playerId) {}
}
