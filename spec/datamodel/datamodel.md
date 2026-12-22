# Data Model

> Entity definitions and relationships. Evolves as features are added.

## Entities

| Entity | Key Fields | Relationships |
|--------|-----------|---------------|\
| **User** | id, username, password_hash, email, role (PLAYER \| ADMIN) | Has many PlayerRoundStates; May be admin of many Rounds |
| **Round** | id, name, status (PENDING \| ACTIVE \| ENDED), created_at, started_at, ended_at, admin_user_id | Has many PlayerRoundStates; Belongs to User (admin) |
| **PlayerRoundState** | id, round_id, player_user_id, joined_at, turn_number, last_turn_submitted_at | Belongs to Round; Belongs to User (player); Has many TurnData |
| **TurnData** | id, player_round_state_id, turn_number, submission_time, game_data_json | Belongs to PlayerRoundState |

## Field Descriptions

### User
- **id:** Unique identifier (UUID or serial).
- **username:** Unique login identifier.
- **password_hash:** Bcrypt/Argon2 hashed password.
- **email:** Contact email address.
- **role:** Determines permissions (PLAYER for regular users, ADMIN for game masters).

### Round
- **id:** Unique identifier for a game round.
- **name:** Human-readable round name or title.
- **status:** Lifecycle state of the round (PENDING = not started, ACTIVE = ongoing, ENDED = concluded).
- **created_at:** Timestamp when the round was created.
- **started_at:** Timestamp when the round transitioned to ACTIVE.
- **ended_at:** Timestamp when the round transitioned to ENDED.
- **admin_user_id:** Foreign key to the User who manages this round (Game Master).

### PlayerRoundState
- **id:** Unique identifier linking a player to a round.
- **round_id:** Foreign key to Round.
- **player_user_id:** Foreign key to User (the player).
- **joined_at:** Timestamp when the player joined the round.
- **turn_number:** Current turn number for this player in this round.
- **last_turn_submitted_at:** Timestamp of the most recent turn submission.

### TurnData
- **id:** Unique identifier for a turn submission.
- **player_round_state_id:** Foreign key to PlayerRoundState.
- **turn_number:** Turn number within the round.
- **submission_time:** Timestamp when the turn was submitted.
- **game_data_json:** JSON blob storing the player's turn data (game state, moves, choices, etc.).

## Relationships Summary

```
User (admin)
  └── Round (has many, 1:N)
        └── PlayerRoundState (has many, 1:N)
              └── TurnData (has many, 1:N)
              └── User (player, N:1)
```

A Round is administered by one User (the GM). A Round has many PlayerRoundStates, one per player in that round. Each PlayerRoundState tracks a Player's progress and history within a specific Round through multiple TurnData records.
