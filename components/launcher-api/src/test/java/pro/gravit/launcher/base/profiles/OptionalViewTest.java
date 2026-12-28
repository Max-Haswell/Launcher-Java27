package pro.gravit.launcher.base.profiles;

import org.junit.jupiter.api.Test;
import pro.gravit.launcher.base.profiles.optional.OptionalDepend;
import pro.gravit.launcher.base.profiles.optional.OptionalFile;
import pro.gravit.launcher.base.profiles.optional.OptionalView;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OptionalViewTest {
    @Test
    void disablingAnOptionalRemovesItsUnneededAutomaticDependencies() {
        OptionalFile dependency = optional("dependency");
        OptionalFile feature = optional("feature", "dependency");
        OptionalView view = createView(feature, dependency);

        view.enable(feature, true, null);
        assertTrue(view.isEnabled(dependency));
        view.disable(feature, null);

        assertFalse(view.isEnabled(feature));
        assertFalse(view.isEnabled(dependency));
    }

    @Test
    void keepsAutomaticDependencyWhileAnotherEnabledFeatureStillNeedsIt() {
        OptionalFile dependency = optional("dependency");
        OptionalFile firstFeature = optional("first", "dependency");
        OptionalFile secondFeature = optional("second", "dependency");
        OptionalView view = createView(firstFeature, secondFeature, dependency);

        view.enable(firstFeature, true, null);
        view.enable(secondFeature, true, null);
        view.disable(firstFeature, null);

        assertFalse(view.isEnabled(firstFeature));
        assertTrue(view.isEnabled(secondFeature));
        assertTrue(view.isEnabled(dependency));
    }

    @Test
    void fixesNewConflictsWithoutMutatingTheSetBeingTraversed() {
        OptionalFile first = optional("first");
        OptionalFile second = optional("second");
        OptionalView view = createView(first, second);
        view.enabled = new LinkedHashSet<>(List.of(first, second));
        first.conflict = new OptionalFile[]{second};

        view.fixDependencies();

        assertTrue(view.isEnabled(first));
        assertFalse(view.isEnabled(second));
    }

    @Test
    void keepsDependencyThatWasEnabledManually() {
        OptionalFile dependency = optional("dependency");
        OptionalFile feature = optional("feature", "dependency");
        OptionalView view = createView(feature, dependency);

        view.enable(dependency, true, null);
        view.enable(feature, true, null);
        view.disable(feature, null);

        assertTrue(view.isEnabled(dependency));
    }

    private static OptionalView createView(OptionalFile... files) {
        ClientProfile profile = new ClientProfileBuilder()
                .setUpdateOptional(new HashSet<>(Arrays.asList(files)))
                .createClientProfile();
        profile.updateOptionalGraph();
        return new OptionalView(profile);
    }

    private static OptionalFile optional(String name, String... dependencies) {
        OptionalFile file = new OptionalFile();
        file.name = name;
        if (dependencies.length > 0) {
            file.dependenciesFile = Arrays.stream(dependencies).map(dependency -> {
                OptionalDepend value = new OptionalDepend();
                value.name = dependency;
                return value;
            }).toArray(OptionalDepend[]::new);
        }
        return file;
    }
}
