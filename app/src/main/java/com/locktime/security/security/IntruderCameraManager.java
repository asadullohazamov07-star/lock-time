package com.locktime.security.security;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureFailure;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.TotalCaptureResult;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;

import com.locktime.security.core.SecurityPrefs;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Silent front-camera capture when repeated wrong PIN attempts occur.
 * Stores photos strictly inside private internal storage (hidden from public gallery).
 */
public final class IntruderCameraManager {
    private static volatile boolean capturing = false;

    private IntruderCameraManager() {
    }

    public static boolean isCapturing() {
        return capturing;
    }

    public static File getIntrudersDir(Context context) {
        File dir = new File(context.getFilesDir(), "intruders");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public static List<File> listIntruderPhotos(Context context) {
        File dir = getIntrudersDir(context);
        File[] files = dir.listFiles((d, name) -> name.endsWith(".jpg"));
        if (files == null || files.length == 0) {
            return Collections.emptyList();
        }
        List<File> list = Arrays.asList(files);
        Collections.sort(list, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return list;
    }

    public static void clearAllPhotos(Context context) {
        File dir = getIntrudersDir(context);
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                f.delete();
            }
        }
    }

    public static void captureSilentSelfie(Context context) {
        if (capturing) return;
        Context appCtx = context.getApplicationContext();
        if (appCtx.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        CameraManager cm = (CameraManager) appCtx.getSystemService(Context.CAMERA_SERVICE);
        if (cm == null) return;

        String frontId = findFrontCameraId(cm);
        if (frontId == null) return;

        final int jpegOrientation = resolvePortraitJpegOrientation(cm, frontId);
        capturing = true;
        HandlerThread ht = new HandlerThread("LockTimeIntruderCam");
        ht.start();
        Handler bgHandler = new Handler(ht.getLooper());

        final CameraDevice[] openCam = new CameraDevice[1];
        final ImageReader reader = ImageReader.newInstance(640, 480, ImageFormat.JPEG, 1);
        final Runnable timeoutTask = () -> closeAll(openCam[0], reader, ht);
        bgHandler.postDelayed(timeoutTask, 6000L);

        try {
            cm.openCamera(frontId, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice camera) {
                    openCam[0] = camera;
                    reader.setOnImageAvailableListener(r -> {
                        Image img = null;
                        try {
                            img = r.acquireLatestImage();
                            if (img != null) {
                                ByteBuffer buf = img.getPlanes()[0].getBuffer();
                                byte[] bytes = new byte[buf.remaining()];
                                buf.get(bytes);
                                File out = new File(getIntrudersDir(appCtx),
                                        "intruder_" + System.currentTimeMillis() + ".jpg");
                                try (FileOutputStream fos = new FileOutputStream(out)) {
                                    fos.write(bytes);
                                }
                                new SecurityPrefs(appCtx).addLog("log_intruder_photo", "");
                                trimOldPhotos(appCtx, 20);
                            }
                        } catch (Exception ignored) {
                        } finally {
                            if (img != null) img.close();
                            bgHandler.removeCallbacks(timeoutTask);
                            closeAll(camera, reader, ht);
                        }
                    }, bgHandler);

                    try {
                        camera.createCaptureSession(
                                Collections.singletonList(reader.getSurface()),
                                new CameraCaptureSession.StateCallback() {
                                    @Override
                                    public void onConfigured(CameraCaptureSession session) {
                                        try {
                                            CaptureRequest.Builder req =
                                                    camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
                                            req.addTarget(reader.getSurface());
                                            req.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
                                            req.set(CaptureRequest.JPEG_ORIENTATION, jpegOrientation);
                                            session.capture(req.build(), new CameraCaptureSession.CaptureCallback() {
                                                @Override
                                                public void onCaptureCompleted(CameraCaptureSession s, CaptureRequest r, TotalCaptureResult res) {
                                                }

                                                @Override
                                                public void onCaptureFailed(CameraCaptureSession s, CaptureRequest r, CaptureFailure f) {
                                                    bgHandler.removeCallbacks(timeoutTask);
                                                    closeAll(camera, reader, ht);
                                                }
                                            }, bgHandler);
                                        } catch (Exception e) {
                                            bgHandler.removeCallbacks(timeoutTask);
                                            closeAll(camera, reader, ht);
                                        }
                                    }

                                    @Override
                                    public void onConfigureFailed(CameraCaptureSession session) {
                                        bgHandler.removeCallbacks(timeoutTask);
                                        closeAll(camera, reader, ht);
                                    }
                                }, bgHandler);
                    } catch (Exception e) {
                        bgHandler.removeCallbacks(timeoutTask);
                        closeAll(camera, reader, ht);
                    }
                }

                @Override
                public void onDisconnected(CameraDevice camera) {
                    bgHandler.removeCallbacks(timeoutTask);
                    closeAll(camera, reader, ht);
                }

                @Override
                public void onError(CameraDevice camera, int error) {
                    bgHandler.removeCallbacks(timeoutTask);
                    closeAll(camera, reader, ht);
                }
            }, bgHandler);
        } catch (SecurityException | CameraAccessException e) {
            bgHandler.removeCallbacks(timeoutTask);
            closeAll(null, reader, ht);
        }
    }

    private static int resolvePortraitJpegOrientation(CameraManager cm, String cameraId) {
        try {
            CameraCharacteristics cc = cm.getCameraCharacteristics(cameraId);
            Integer sensorOrientation = cc.get(CameraCharacteristics.SENSOR_ORIENTATION);
            if (sensorOrientation != null) {
                return sensorOrientation % 360;
            }
        } catch (Exception ignored) {
        }
        return 270;
    }

    private static void trimOldPhotos(Context ctx, int keepMax) {
        List<File> all = listIntruderPhotos(ctx);
        for (int i = keepMax; i < all.size(); i++) {
            all.get(i).delete();
        }
    }

    private static String findFrontCameraId(CameraManager cm) {
        try {
            String fallback = null;
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics cc = cm.getCameraCharacteristics(id);
                Integer facing = cc.get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT) {
                    return id;
                }
                if (fallback == null) fallback = id;
            }
            return fallback;
        } catch (Exception e) {
            return null;
        }
    }

    private static synchronized void closeAll(CameraDevice camera, ImageReader reader, HandlerThread ht) {
        try {
            if (camera != null) camera.close();
        } catch (Exception ignored) {
        }
        try {
            if (reader != null) reader.close();
        } catch (Exception ignored) {
        }
        try {
            ht.quitSafely();
        } catch (Exception ignored) {
        }
        capturing = false;
    }
}
