from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "modules/MojangSupport_module/src/main/java/pro/gravit/launchermodules/mojangsupport/MicrosoftAuthCoreProvider.java"
OLD = """    private void checkMinecraftOwnership(String xstsToken, String uhs) throws IOException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(makeURI("https://api.minecraftservices.com/entitlements/mcstore"))
                .header("Authorization", "Bearer " + xstsToken)
                .GET()
                .build();
        HttpResponse<String> response = null;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while checking Minecraft ownership", e);
        }
        logger.debug("Minecraft entitlements: {}", response.body());
    }
"""
NEW = """    private void checkMinecraftOwnership(String xstsToken, String uhs) throws IOException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(makeURI("https://api.minecraftservices.com/entitlements/mcstore"))
                .header("Authorization", "Bearer " + xstsToken)
                .GET()
                .build();
        HttpResponse<String> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while checking Minecraft ownership", e);
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new AuthException("Minecraft ownership check failed (HTTP " + response.statusCode() + ")");
        }

        JsonElement entitlements = Launcher.gsonManager.gson.fromJson(response.body(), JsonElement.class);
        if (entitlements == null || !entitlements.isJsonObject() || !entitlements.getAsJsonObject().has("items")
                || !entitlements.getAsJsonObject().get("items").isJsonArray()) {
            throw new AuthException("Minecraft ownership response is invalid");
        }
        boolean ownsMinecraft = false;
        for (JsonElement item : entitlements.getAsJsonObject().getAsJsonArray("items")) {
            if (!item.isJsonObject() || !item.getAsJsonObject().has("name")) {
                continue;
            }
            String name = item.getAsJsonObject().get("name").getAsString();
            if ("game_minecraft".equals(name) || "product_minecraft".equals(name)) {
                ownsMinecraft = true;
                break;
            }
        }
        if (!ownsMinecraft) {
            throw new AuthException("Microsoft account does not own Minecraft Java Edition");
        }
    }
"""


def patch_text(source: str) -> str:
    if NEW in source:
        return source
    count = source.count(OLD)
    if count != 1:
        raise SystemExit(f"Cannot patch Microsoft ownership validation: expected one method, found {count}")
    return source.replace(OLD, NEW, 1)


def main() -> None:
    source = SOURCE.read_text(encoding="utf-8")
    patched = patch_text(source)
    if patched != source:
        SOURCE.write_text(patched, encoding="utf-8")


if __name__ == "__main__":
    main()
