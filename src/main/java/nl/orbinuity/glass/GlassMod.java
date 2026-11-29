package nl.orbinuity.glass;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface GlassMod {
    String modId();
    String modName();
    String modVersion();
    String modIconPath();
    String modDescription();
    String modWebsite() default "";
    String[] depends() default {};
    String[] loadAfter() default {};
}