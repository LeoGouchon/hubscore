package com.leogouchon.hubscore.user_service.controller;

import com.leogouchon.hubscore.common.dto.PaginatedResponseDTO;
import com.leogouchon.hubscore.user_service.dto.UserResponseDTO;
import com.leogouchon.hubscore.user_service.entity.Users;
import com.leogouchon.hubscore.user_service.service.UserService;
import com.leogouchon.hubscore.user_service.utils.UsersMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping(
        value = "/api/v1/users"
)
@Tag(name = "User")
@PreAuthorize("hasRole('ADMIN')")
public class UserController {

    private final UserService userService;

    @Autowired
    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @Operation(summary = "List users")
    @ApiResponse(responseCode = "200", description = "Users found")
    @ApiResponse(responseCode = "401", description = "Unauthorized", content = {@Content(schema = @Schema())})
    @ApiResponse(responseCode = "403", description = "Forbidden", content = {@Content(schema = @Schema())})
    public ResponseEntity<PaginatedResponseDTO<UserResponseDTO>> getUsers(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(0) @Max(50) int size
    ) {
        Page<Users> usersPage = userService.getUsers(page, size);
        PaginatedResponseDTO<UserResponseDTO> response = new PaginatedResponseDTO<>(
                usersPage.getContent().stream().map(UsersMapper::toUserResponseDTO).toList(),
                usersPage.getNumber(),
                usersPage.getTotalPages(),
                usersPage.getTotalElements(),
                usersPage.getSize()
        );
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a user")
    @ApiResponse(responseCode = "200", description = "User with given id found")
    @ApiResponse(responseCode = "404", description = "User not found", content = {@Content(schema = @Schema())})
    @ApiResponse(responseCode = "401", description = "Unauthorized", content = {@Content(schema = @Schema())})
    @ApiResponse(responseCode = "403", description = "Forbidden", content = {@Content(schema = @Schema())})
    public ResponseEntity<UserResponseDTO> getUserById(@PathVariable UUID id) {
        Users user = userService.getUserById(id);
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }
        return ResponseEntity.ok(UsersMapper.toUserResponseDTO(user));
    }

    @PostMapping
    @Operation(summary = "Create a user")
    @ApiResponse(responseCode = "201", description = "User created")
    @ApiResponse(responseCode = "400", description = "Bad request", content = {@Content(schema = @Schema())})
    @ApiResponse(responseCode = "401", description = "Unauthorized", content = {@Content(schema = @Schema())})
    @ApiResponse(responseCode = "403", description = "Forbidden", content = {@Content(schema = @Schema())})
    public ResponseEntity<Users> createUser(@RequestBody Users users) {
        if (!users.getEmail().matches("^[\\w-.]+@([\\w-]+\\.)+[\\w-]{2,4}$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid email format");
        }
        Users createdUsers = userService.createUser(users);
        URI location = URI.create("/api/users/" + createdUsers.getId());
        return ResponseEntity.created(location).body(createdUsers);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a user")
    @ApiResponse(responseCode = "201", description = "Player updated")
    @ApiResponse(responseCode = "400", description = "Bad request", content = {@Content(schema = @Schema())})
    @ApiResponse(responseCode = "401", description = "Unauthorized", content = {@Content(schema = @Schema())})
    @ApiResponse(responseCode = "403", description = "Forbidden", content = {@Content(schema = @Schema())})
    public ResponseEntity<Users> updateUser(@PathVariable UUID id, @RequestBody Users users) {
        users.setId(id);
        Users updatedUsers = userService.updateUser(users);
        return ResponseEntity.created(URI.create("/api/users/" + updatedUsers.getId())).body(updatedUsers);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a user")
    @ApiResponse(responseCode = "204", description = "User deleted successfully")
    @ApiResponse(responseCode = "404", description = "User to delete not found", content = {@Content(schema = @Schema())})
    @ApiResponse(responseCode = "401", description = "Unauthorized", content = {@Content(schema = @Schema())})
    @ApiResponse(responseCode = "403", description = "Forbidden", content = {@Content(schema = @Schema())})
    public ResponseEntity<Void> deleteUser(@PathVariable UUID id) {
        userService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }
}
