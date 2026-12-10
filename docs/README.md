# Shiro Live Test - Guest Client (Astro)

Static Astro site. Landing screen with the two gamers, then "Tap to Join" reveals the room code form.

## Run locally
```bash
npm install
npm run dev      # http://localhost:4321
npm run build    # output in dist/
```

## Deploy to Vercel
1. Push this folder to a GitHub repo.
2. Vercel -> Add New Project -> import the repo. Framework preset: **Astro** (auto-detected), no other settings.
3. Optional: set `PUBLIC_SUPABASE_URL` and `PUBLIC_SUPABASE_ANON_KEY` under Settings -> Environment Variables
   (see `.env.example`). If unset, the values in `src/scripts/live.js` are used.
   Only ever use the anon/publishable key.

Invite links: `https://your-app.vercel.app/?code=ABCDEF` skips the landing and opens the join form with the code filled in.

## Structure
- `src/pages/index.astro` - page and all game views (join, lobby, play, standings)
- `src/components/Landing.astro`, `Gamer.astro` - landing screen and the SVG characters
- `src/scripts/live.js` - Supabase realtime logic (ported from the old single file)
- `src/styles/base.css` (original theme) and `app.css` (landing + responsive)
