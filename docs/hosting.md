# Hosting the showcase

The public site runs the `showcase` profile. It differs from the demo profile, which must never be online:

| | demo, at home | showcase, online |
| --- | --- | --- |
| Sign-in | Any number, code on screen | Guests only, no number |
| Moderator | `9000000001` | None |
| Secrets | Fixed, public in the code | Your own. It does not start without them |
| What people write | Stays | Deleted every two hours |

## On one server

You need a server with Docker, about 4 GB of memory, ports 80 and 443 open, and a domain that points to it. ARM and x86
both work.

```
git clone https://github.com/rawat-chandan/LocalPulse.git && cd LocalPulse
cat > .env <<END
SITE=your-domain.example
JWT_SECRET=$(openssl rand -hex 32)
PHONE_PEPPER=$(openssl rand -hex 32)
DATABASE_PASSWORD=$(openssl rand -hex 32)
END
docker compose -f compose.showcase.yml up -d --build
```

Caddy gets the HTTPS certificate by itself. Only Caddy is reachable from outside; the databases and the model are not.
`.env` is ignored by git. Keep it that way.

To update, run `git pull` and the last command again.

## With the frontend on GitHub Pages

The API still needs the server above. Two settings connect them:

- On the server, add `WEB_ORIGINS=https://rawat-chandan.github.io` to `.env`. Other sites stay locked out.
- Build the frontend with `BASE_PATH=/LocalPulse/ VITE_API_URL=https://your-domain.example npm run build`.

Live updates and offline mode work across the two sites.
