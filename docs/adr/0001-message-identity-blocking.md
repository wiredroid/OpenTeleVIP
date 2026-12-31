# 0001 Block a message by identity and forward restricted content as a local copy

## Context

Users want to hide a single spam message from the long-press menu in one tap, without
blocking its sender or inventing keywords, and want to be able to restore it by
deleting the rule. Captions can be edited after posting. Some channels and groups
disallow forwarding.

## Decision

- The long-press **Block Message** action records the message identity (chat + message
  id) in a separate message-block rule list. Hiding checks that identity before any
  keyword matching. Deleting the entry restores the message.
- The block control floats above the selected message as a pill; **Forward to Saved
  Messages** is a fixed action-bar item that sends the selection to the user's self chat.
- Forwarding a restricted message is performed as a local copy, switching on the
  content-saving exception only when the message or its chat is restricted.

## Consequences

- Blocked messages survive caption edits and remove the cell, its checkbox and its
  avatar together.
- Identity blocks do not leak into keyword rules and are managed separately.
- Restricted media is copied from locally available content; when no local media is
  available only the text is copied.
