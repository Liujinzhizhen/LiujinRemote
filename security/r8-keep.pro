# Keep the entry Activity: Android launches it by name from AndroidManifest.xml.
-keep public class com.liujin.remote.MainActivity {
    public <init>();
}

# Keep custom views referenced by name from layout XML. LayoutInflater
# instantiates these classes reflectively, so both the class name and the
# matching constructors must remain visible.
-keep public class com.liujin.remote.CoverImageView {
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keep public class com.liujin.remote.OutlinedTextView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keep public class com.liujin.remote.LiquidGlassView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keep public class com.liujin.remote.NavIndicatorView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keep public class com.liujin.remote.NavWaveView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keep public class com.liujin.remote.DepthIconView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
}

# Keep source names and line numbers so a generated mapping file can be used to
# understand readable stack traces. Method/field/class names are still
# minified.
-keepattributes SourceFile,LineNumberTable
