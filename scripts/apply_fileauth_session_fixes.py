from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "modules/FileAuthSystem_module/src/main/java/pro/gravit/launchermodules/fileauthsystem/providers/FileSystemAuthCoreProvider.java"
REPLACEMENTS = (
    (
        """        if (context != null) {
            AuthPlainPassword plainPassword = (AuthPlainPassword) password;
            if (password == null) {
                throw AuthException.wrongPassword();
            }
            if (!passwordVerifier.check(user.password, plainPassword.password)) {
""",
        """        if (context != null) {
            if (!(password instanceof AuthPlainPassword plainPassword)) {
                throw AuthException.wrongPassword();
            }
            if (!passwordVerifier.check(user.password, plainPassword.password)) {
""",
        "password type validation",
    ),
    (
        """        if (session.expireIn.isBefore(LocalDateTime.now(ZoneOffset.UTC)))
            throw new OAuthAccessTokenExpired();
""",
        """        if (oauthTokenExpire != 0 && (session.expireIn == 0
                || session.expireIn <= LocalDateTime.now(ZoneOffset.UTC).toEpochSecond(ZoneOffset.UTC))) {
            throw new OAuthAccessTokenExpired();
        }
""",
        "persisted session expiry check",
    ),
    (
        """        if (oauthTokenExpire != 0) {
            session.update(Duration.ofSeconds(oauthTokenExpire));
        }
        return AuthManager.AuthReport.ofOAuth(session.accessToken, session.refreshToken, oauthTokenExpire, session);
""",
        """        if (oauthTokenExpire != 0) {
            session.update(Duration.ofSeconds(oauthTokenExpire));
        } else {
            session.expireIn = 0;
        }
        return AuthManager.AuthReport.ofOAuth(session.accessToken, session.refreshToken, oauthTokenExpire, session);
""",
        "refresh expiry update",
    ),
    (
        """    public AuthManager.AuthReport sudo(User user, boolean shadow) {
        UserEntity entity = (UserEntity) user;
        UserSessionEntity session = new UserSessionEntity(entity);
        addNewSession(session);
""",
        """    public AuthManager.AuthReport sudo(User user, boolean shadow) {
        UserEntity entity = (UserEntity) user;
        UserSessionEntity session = new UserSessionEntity(entity);
        if (oauthTokenExpire != 0) {
            session.update(Duration.ofSeconds(oauthTokenExpire));
        }
        addNewSession(session);
""",
        "sudo session expiry",
    ),
    (
        """        public transient LocalDateTime expireIn;
""",
        """        public long expireIn;
""",
        "persisted expiry field",
    ),
    (
        """        public void update(Duration duration) {
            this.expireIn = LocalDateTime.now().plus(duration);
        }
""",
        """        public void update(Duration duration) {
            this.expireIn = LocalDateTime.now(ZoneOffset.UTC).plus(duration).toEpochSecond(ZoneOffset.UTC);
        }
""",
        "epoch expiry storage",
    ),
    (
        """        public long getExpireIn() {
            return expireIn.toEpochSecond(ZoneOffset.UTC);
        }
""",
        """        public long getExpireIn() {
            return expireIn;
        }
""",
        "epoch expiry accessor",
    ),
    (
        """    private UserSessionEntity getSessionByRefreshToken(String refreshToken) {
        return sessions.stream().filter(e -> e.accessToken != null && e.refreshToken.equals(refreshToken)).findFirst().orElse(null);
    }
""",
        """    private UserSessionEntity getSessionByRefreshToken(String refreshToken) {
        if (refreshToken == null) {
            return null;
        }
        return sessions.stream().filter(e -> e.refreshToken != null && e.refreshToken.equals(refreshToken)).findFirst().orElse(null);
    }
""",
        "refresh token lookup",
    ),
)


def patch_text(source: str) -> str:
    for old, new, label in REPLACEMENTS:
        if new in source:
            continue
        count = source.count(old)
        if count != 1:
            raise SystemExit(f"Cannot patch FileAuthSystem ({label}): expected one source block, found {count}")
        source = source.replace(old, new, 1)
    return source


def main() -> None:
    source = SOURCE.read_text(encoding="utf-8")
    patched = patch_text(source)
    if patched != source:
        SOURCE.write_text(patched, encoding="utf-8")


if __name__ == "__main__":
    main()
