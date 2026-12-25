package pro.gravit.launcher.base.request.auth.password;

import pro.gravit.launcher.core.LauncherNetworkAPI;
import pro.gravit.launcher.base.request.auth.AuthRequest;

public class AuthPlainPassword implements AuthRequest.AuthPasswordInterface {
    // Gson populates network DTOs reflectively; keep this non-final to avoid reflective final-field mutation.
    @LauncherNetworkAPI
    public String password;

    public AuthPlainPassword(String password) {
        this.password = password;
    }

    @Override
    public boolean check() {
        return true;
    }
}
