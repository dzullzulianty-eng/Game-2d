package id.pixelFarm.game;

import android.content.Context;
import android.opengl.Matrix;
import android.net.Uri;
import android.util.AttributeSet;
import android.util.Log;
import android.view.Choreographer;
import android.view.TextureView;
import android.widget.FrameLayout;

import com.google.android.filament.Engine;
import com.google.android.filament.Filament;
import com.google.android.filament.Renderer;
import com.google.android.filament.TransformManager;
import com.google.android.filament.android.UiHelper;
import com.google.android.filament.gltfio.Animator;
import com.google.android.filament.utils.Float3;
import com.google.android.filament.utils.Manipulator;
import com.google.android.filament.utils.ModelViewer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

/**
 * Small transparent Filament viewport for Bima. The existing Canvas world remains
 * responsible for movement, collision, camera and touch controls; this view only
 * draws the rigged GLB at the Canvas-computed screen position.
 */
public final class Bima3DView extends TextureView implements Choreographer.FrameCallback {
    public interface ModelLoadListener {
        void onModelReady();
        void onModelError(String message);
    }

    private static final String TAG = "Bima3DView";
    private static final float TWO_PI = (float) (Math.PI * 2.0);

    private static boolean filamentInitialized;

    private UiHelper uiHelper;
    private ModelViewer modelViewer;
    private ModelLoadListener loadListener;

    private boolean initializeStarted;
    private boolean rendering;
    private boolean destroyed;
    private boolean modelReady;
    private boolean errorReported;

    private float walkPhase;
    private boolean moving;
    private int facing;
    private int lastAppliedFacing = -1;

    private int rootEntity = -1;
    private float[] baseRootTransform;
    private Uri pendingModelUri;

    public Bima3DView(Context context) {
        super(context);
        configureView();
    }

    public Bima3DView(Context context, AttributeSet attrs) {
        super(context, attrs);
        configureView();
    }

    private void configureView() {
        setAlpha(0f);
        setClickable(false);
        setFocusable(false);
        setFocusableInTouchMode(false);
    }

    public void setModelLoadListener(ModelLoadListener listener) {
        loadListener = listener;
    }

    /**
     * Called after this TextureView has been measured and attached to the game.
     */
    public void initializeRenderer() {
        if (initializeStarted || destroyed) return;
        if (getWidth() <= 0 || getHeight() <= 0) {
            post(this::initializeRenderer);
            return;
        }
        initializeStarted = true;

        try {
            synchronized (Bima3DView.class) {
                if (!filamentInitialized) {
                    Filament.init();
                    filamentInitialized = true;
                }
            }

            uiHelper = new UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK);
            uiHelper.setOpaque(false);

            Manipulator cameraManipulator = new Manipulator.Builder()
                    .targetPosition(0.0f, 0.0f, -4.0f)
                    .viewport(getWidth(), getHeight())
                    .build(Manipulator.Mode.ORBIT);

            Engine engine = Engine.create();
            modelViewer = new ModelViewer(this, engine, uiHelper, cameraManipulator);
            modelViewer.setAutoPlayAnimations(false);
            modelViewer.getView().setBlendMode(
                    com.google.android.filament.View.BlendMode.TRANSLUCENT);

            Renderer.ClearOptions clearOptions = new Renderer.ClearOptions();
            clearOptions.setClearColor(0.0, 0.0, 0.0, 0.0);
            clearOptions.setClear(true);
            clearOptions.setDiscard(false);
            modelViewer.getRenderer().setClearOptions(clearOptions);

            startRendering();
            if (pendingModelUri != null) {
                Uri uri = pendingModelUri;
                pendingModelUri = null;
                loadModelFromUri(uri);
            }
        } catch (Throwable error) {
            reportError(error);
        }
    }

    /**
     * Imports the user's GLB through Android's Storage Access Framework.
     * The selected file remains in its original location on the device.
     */
    public void loadModelFromUri(Uri uri) {
        if (uri == null || destroyed) return;
        if (modelViewer == null) {
            pendingModelUri = uri;
            return;
        }

        try {
            modelReady = false;
            errorReported = false;
            setAlpha(0.0f);
            rootEntity = -1;
            baseRootTransform = null;
            lastAppliedFacing = -1;

            byte[] modelBytes;
            try (InputStream input = getContext().getContentResolver().openInputStream(uri);
                 ByteArrayOutputStream output = new ByteArrayOutputStream(1024 * 1024)) {
                if (input == null) throw new IOException("File GLB tidak dapat dibuka.");
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (count > 0) output.write(buffer, 0, count);
                    if (output.size() > 48 * 1024 * 1024) {
                        throw new IOException("Ukuran GLB melebihi batas 48 MiB.");
                    }
                }
                modelBytes = output.toByteArray();
            }

            if (modelBytes.length < 20
                    || modelBytes[0] != 'g' || modelBytes[1] != 'l'
                    || modelBytes[2] != 'T' || modelBytes[3] != 'F') {
                throw new IOException("File yang dipilih bukan GLB 2.0 yang valid.");
            }

            ByteBuffer glb = ByteBuffer.allocateDirect(modelBytes.length);
            glb.put(modelBytes);
            glb.flip();
            modelViewer.loadModelGlb(glb);
            startRendering();
            Log.i(TAG, "File GLB dipilih: " + uri);
        } catch (Throwable error) {
            reportError(error);
        }
    }

    public void updateCharacterFrame(float centerX, float feetY, float tileSize,
                                     int direction, boolean isMoving, float phase) {
        facing = direction;
        moving = isMoving;
        walkPhase = phase;

        int targetHeight = Math.max(64, Math.round(tileSize * 2.0f));
        int targetWidth = Math.max(36, Math.round(targetHeight * 0.52f));
        FrameLayout.LayoutParams params = getLayoutParams() instanceof FrameLayout.LayoutParams
                ? (FrameLayout.LayoutParams) getLayoutParams()
                : new FrameLayout.LayoutParams(targetWidth, targetHeight);
        if (params.width != targetWidth || params.height != targetHeight) {
            params.width = targetWidth;
            params.height = targetHeight;
            setLayoutParams(params);
        }

        setTranslationX(centerX - targetWidth * 0.5f);
        setTranslationY(feetY - targetHeight + getResources().getDisplayMetrics().density * 1.5f);
    }

    public void startRendering() {
        if (destroyed) return;
        rendering = true;
        Choreographer.getInstance().removeFrameCallback(this);
        Choreographer.getInstance().postFrameCallback(this);
    }

    public void stopRendering() {
        rendering = false;
        Choreographer.getInstance().removeFrameCallback(this);
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!rendering || destroyed || modelViewer == null) return;

        try {
            if (modelReady) {
                Animator animator = modelViewer.getAnimator();
                if (animator != null && animator.getAnimationCount() > 0) {
                    float animationTime = moving
                            ? (wrapPhase(walkPhase) / TWO_PI)
                            : 0.0f;
                    animator.applyAnimation(0, animationTime);
                    animator.updateBoneMatrices();
                }
                applyFacingIfChanged();
            }

            // ModelViewer streams textures/materials and populates Filament's scene here.
            modelViewer.render(frameTimeNanos);

            if (!modelReady && modelViewer.getAsset() != null
                    && modelViewer.getProgress() >= 0.999f) {
                finishModelLoad();
            }
        } catch (Throwable error) {
            reportError(error);
        }

        if (rendering && !destroyed) {
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    private void finishModelLoad() {
        if (modelReady || modelViewer == null || modelViewer.getAsset() == null) return;

        modelViewer.transformToUnitCube(new Float3(0.0f, 0.0f, -4.0f));

        TransformManager transforms = modelViewer.getEngine().getTransformManager();
        rootEntity = modelViewer.getAsset().getRoot();
        if (!transforms.hasComponent(rootEntity)) {
            throw new IllegalStateException("Root transform Bima tidak ditemukan.");
        }
        // TransformManager instances are transient; keep the stable entity ID only.
        int rootInstance = transforms.getInstance(rootEntity);
        baseRootTransform = transforms.getTransform(rootInstance, null);

        modelReady = true;
        applyFacingIfChanged();
        setAlpha(1.0f);

        if (loadListener != null) loadListener.onModelReady();
        Log.i(TAG, "Bima GLB siap: skinned model dan animasi jalan berhasil dimuat.");
    }

    private void applyFacingIfChanged() {
        if (rootEntity < 0 || baseRootTransform == null || facing == lastAppliedFacing) return;

        float angle;
        switch (facing) {
            case CharacterAnimator.FACE_UP:
                angle = 180.0f;
                break;
            case CharacterAnimator.FACE_LEFT:
                angle = -90.0f;
                break;
            case CharacterAnimator.FACE_RIGHT:
                angle = 90.0f;
                break;
            case CharacterAnimator.FACE_DOWN:
            default:
                angle = 0.0f;
                break;
        }

        float[] rotation = new float[16];
        float[] transformed = new float[16];
        Matrix.setRotateM(rotation, 0, angle, 0.0f, 1.0f, 0.0f);
        Matrix.multiplyMM(transformed, 0, baseRootTransform, 0, rotation, 0);
        TransformManager transforms = modelViewer.getEngine().getTransformManager();
        if (!transforms.hasComponent(rootEntity)) return;
        int currentInstance = transforms.getInstance(rootEntity);
        transforms.setTransform(currentInstance, transformed);
        lastAppliedFacing = facing;
    }

    private static float wrapPhase(float phase) {
        float result = phase % TWO_PI;
        return result < 0.0f ? result + TWO_PI : result;
    }

    private void reportError(Throwable error) {
        Log.e(TAG, "Tidak dapat menginisialisasi atau merender model Bima.", error);
        if (errorReported) return;
        errorReported = true;
        setAlpha(0.0f);
        if (loadListener != null) {
            String message = error.getMessage();
            loadListener.onModelError(message == null || message.isEmpty()
                    ? error.getClass().getSimpleName() : message);
        }
    }

    public void destroyRenderer() {
        if (destroyed) return;
        destroyed = true;
        stopRendering();

        try {
            if (uiHelper != null) uiHelper.detach();
            if (modelViewer != null) {
                Engine engine = modelViewer.getEngine();
                engine.flushAndWait();
                engine.destroy();
            }
        } catch (Throwable error) {
            Log.w(TAG, "Cleanup Filament selesai dengan peringatan.", error);
        } finally {
            modelViewer = null;
            uiHelper = null;
            modelReady = false;
            setAlpha(0.0f);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stopRendering();
        super.onDetachedFromWindow();
    }
}
