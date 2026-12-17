# Local setup (macOS, no Docker)

```bash
brew install postgresql@16 mongodb/brew/mongodb-community   # mongodb needs: brew tap mongodb/brew
brew services start postgresql@16
brew services start mongodb-community
createdb crm        # uses your macOS user; DATABASE_URL below matches that
```

Stop them later with `brew services stop postgresql@16 mongodb-community`.
