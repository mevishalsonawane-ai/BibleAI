# Divine Harmony church server

The only networked part of Divine Harmony. The Bible, songs, study and service planning all work
without it. A church runs one small server so members can join a private group, receive
announcements and follow the service order the pastor publishes.

## Run

```sh
gradle :server:run                       # http://localhost:8080, data in ./divine-harmony.db
# or
docker build -f server/Dockerfile -t divine-harmony-server .
docker run -p 8080:8080 -v dh-data:/data divine-harmony-server
```

Put it behind HTTPS (for example Caddy or a cloud load balancer). The app refuses plain `http://`
addresses except on a local network.

Behind a reverse proxy, set `TRUST_PROXY=true` so sign-ups and invite codes are rate-limited per member's
address (from `X-Forwarded-For`) rather than once for the whole church, which would refuse members when many
join on the same Sunday. Only set it when the server cannot be reached except through the proxy.
Group creation is limited to 10 per hour per address; `GROUP_CREATION_CODE` closes it to everyone without the code.

## How membership is enforced

* Each device registers once and receives a random token; only its SHA-256 hash is stored.
* Creating a group makes you its admin. Admins create invite codes (8 characters, 14 days, 50 uses).
* An invite code puts you on the waiting list. Nothing in the group is visible until an admin approves you.
* Members read. Contributors and admins publish announcements and service orders.
* The last admin cannot leave or be demoted, so a group is never left without someone to manage it.

Every rule is checked on the server (`Policy` in `Model.kt`); the app only reflects them.

## API

| Method | Path | Who |
| --- | --- | --- |
| POST | `/v1/users` `{name}` | anyone → `{id, name, token}` |
| GET/PUT | `/v1/me` | signed in |
| GET/POST | `/v1/groups` | signed in (POST creates, you become admin) |
| POST | `/v1/join` `{code}` | signed in → pending membership |
| GET | `/v1/groups/{g}/members` | active members (admins also see requests) |
| POST | `/v1/groups/{g}/invites` | admin |
| POST | `/v1/groups/{g}/members/{u}/approve` | admin |
| PUT | `/v1/groups/{g}/members/{u}/role` `{role}` | admin |
| DELETE | `/v1/groups/{g}/members/{u}` | admin, or yourself to leave |
| GET/POST | `/v1/groups/{g}/posts` | read: members; publish: contributors and admins |
| DELETE | `/v1/groups/{g}/posts/{p}` | admin or author |
| PUT/DELETE | `/v1/groups/{g}/posts/{p}/response` | approved members: “I’ll come” to an event, “I’m praying” for a prayer request (only the count is shared) |
