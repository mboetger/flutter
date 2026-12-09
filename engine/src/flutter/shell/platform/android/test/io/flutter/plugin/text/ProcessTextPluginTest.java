package io.flutter.plugin.text;

import static io.flutter.Build.API_LEVELS;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.annotation.TargetApi;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageItemInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import io.flutter.embedding.engine.dart.DartExecutor;
import io.flutter.embedding.engine.plugins.activity.ActivityPluginBinding;
import io.flutter.embedding.engine.systemchannels.ProcessTextChannel;
import io.flutter.plugin.common.BinaryMessenger;
import io.flutter.plugin.common.MethodCall;
import io.flutter.plugin.common.MethodChannel;
import io.flutter.plugin.common.StandardMethodCodec;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.robolectric.shadows.ShadowLooper;

@RunWith(AndroidJUnit4.class)
@TargetApi(API_LEVELS.API_24)
@RequiresApi(API_LEVELS.API_24)
public class ProcessTextPluginTest {

  private static void sendToBinaryMessageHandler(
      BinaryMessenger.BinaryMessageHandler binaryMessageHandler, String method, Object args) {
    MethodCall methodCall = new MethodCall(method, args);
    ByteBuffer encodedMethodCall = StandardMethodCodec.INSTANCE.encodeMethodCall(methodCall);
    binaryMessageHandler.onMessage(
        (ByteBuffer) encodedMethodCall.flip(), mock(BinaryMessenger.BinaryReply.class));
  }

  @Test
  public void respondsToProcessTextChannelMessage() {
    ArgumentCaptor<BinaryMessenger.BinaryMessageHandler> binaryMessageHandlerCaptor =
        ArgumentCaptor.forClass(BinaryMessenger.BinaryMessageHandler.class);
    DartExecutor mockDartExecutor = mock(DartExecutor.class);
    BinaryMessenger mockBinaryMessenger = mock(BinaryMessenger.class);
    when(mockDartExecutor.getBinaryMessenger()).thenReturn(mockBinaryMessenger);
    doReturn(null).when(mockBinaryMessenger).makeBackgroundTaskQueue();
    ProcessTextChannel.ProcessTextMethodHandler mockHandler =
        mock(ProcessTextChannel.ProcessTextMethodHandler.class);
    PackageManager mockPackageManager = mock(PackageManager.class);
    ProcessTextChannel processTextChannel =
        new ProcessTextChannel(mockDartExecutor, mockPackageManager);

    processTextChannel.setMethodHandler(mockHandler);

    verify(mockBinaryMessenger, times(1))
        .setMessageHandler(any(String.class), binaryMessageHandlerCaptor.capture());

    BinaryMessenger.BinaryMessageHandler binaryMessageHandler =
        binaryMessageHandlerCaptor.getValue();

    sendToBinaryMessageHandler(binaryMessageHandler, "ProcessText.queryTextActions", null);

    verify(mockHandler).queryTextActions();
  }

  @Test
  public void performQueryTextActions() {
    DartExecutor mockDartExecutor = mock(DartExecutor.class);
    BinaryMessenger mockBinaryMessenger = mock(BinaryMessenger.class);
    when(mockDartExecutor.getBinaryMessenger()).thenReturn(mockBinaryMessenger);
    doReturn(null).when(mockBinaryMessenger).makeBackgroundTaskQueue();
    PackageManager mockPackageManager = mock(PackageManager.class);
    ProcessTextChannel processTextChannel =
        new ProcessTextChannel(mockDartExecutor, mockPackageManager);

    // Set up mocked result for PackageManager.queryIntentActivities.
    ResolveInfo action1 = createFakeResolveInfo("Action1", mockPackageManager);
    ResolveInfo action2 = createFakeResolveInfo("Action2", mockPackageManager);
    List<ResolveInfo> infos = new ArrayList<ResolveInfo>(Arrays.asList(action1, action2));
    Intent intent = new Intent().setAction(Intent.ACTION_PROCESS_TEXT).setType("text/plain");
    when(mockPackageManager.queryIntentActivities(
            any(Intent.class), any(PackageManager.ResolveInfoFlags.class)))
        .thenReturn(infos);

    // ProcessTextPlugin should retrieve the mocked text actions.
    ProcessTextPlugin processTextPlugin = new ProcessTextPlugin(processTextChannel);
    Map<String, String> textActions = processTextPlugin.queryTextActions();
    final String action1Id = "mockActivityName.Action1";
    final String action2Id = "mockActivityName.Action2";
    assertEquals(textActions, Map.of(action1Id, "Action1", action2Id, "Action2"));
  }

  @Test
  public void performProcessTextActionWithNoReturnedValue() {
    DartExecutor mockDartExecutor = mock(DartExecutor.class);
    BinaryMessenger mockBinaryMessenger = mock(BinaryMessenger.class);
    when(mockDartExecutor.getBinaryMessenger()).thenReturn(mockBinaryMessenger);
    doReturn(null).when(mockBinaryMessenger).makeBackgroundTaskQueue();
    PackageManager mockPackageManager = mock(PackageManager.class);
    ProcessTextChannel processTextChannel =
        new ProcessTextChannel(mockDartExecutor, mockPackageManager);

    // Set up mocked result for PackageManager.queryIntentActivities.
    ResolveInfo action1 = createFakeResolveInfo("Action1", mockPackageManager);
    ResolveInfo action2 = createFakeResolveInfo("Action2", mockPackageManager);
    List<ResolveInfo> infos = new ArrayList<ResolveInfo>(Arrays.asList(action1, action2));
    when(mockPackageManager.queryIntentActivities(
            any(Intent.class), any(PackageManager.ResolveInfoFlags.class)))
        .thenReturn(infos);

    // ProcessTextPlugin should retrieve the mocked text actions.
    ProcessTextPlugin processTextPlugin = new ProcessTextPlugin(processTextChannel);
    Map<String, String> textActions = processTextPlugin.queryTextActions();
    final String action1Id = "mockActivityName.Action1";
    final String action2Id = "mockActivityName.Action2";
    assertEquals(textActions, Map.of(action1Id, "Action1", action2Id, "Action2"));

    // Set up the activity binding.
    ActivityPluginBinding mockActivityPluginBinding = mock(ActivityPluginBinding.class);
    Activity mockActivity = mock(Activity.class);
    when(mockActivityPluginBinding.getActivity()).thenReturn(mockActivity);
    processTextPlugin.onAttachedToActivity(mockActivityPluginBinding);

    // Execute the first action.
    String textToBeProcessed = "Flutter!";
    MethodChannel.Result result = mock(MethodChannel.Result.class);
    processTextPlugin.processTextAction(action1Id, textToBeProcessed, false, result);
    ShadowLooper.runUiThreadTasks();

    // Activity.startActivityForResult should have been called.
    ArgumentCaptor<Intent> intentCaptor = ArgumentCaptor.forClass(Intent.class);
    verify(mockActivity, times(1)).startActivityForResult(intentCaptor.capture(), anyInt());
    Intent intent = intentCaptor.getValue();
    assertEquals(textToBeProcessed, intent.getStringExtra(Intent.EXTRA_PROCESS_TEXT));

    // Simulate an Android activity answer which does not return a value.
    Intent resultIntent = new Intent();
    processTextPlugin.onActivityResult(result.hashCode(), Activity.RESULT_OK, resultIntent);

    // Success with no returned value is expected.
    verify(result).success(null);
  }

  @Test
  public void performProcessTextActionWithReturnedValue() {
    DartExecutor mockDartExecutor = mock(DartExecutor.class);
    BinaryMessenger mockBinaryMessenger = mock(BinaryMessenger.class);
    when(mockDartExecutor.getBinaryMessenger()).thenReturn(mockBinaryMessenger);
    doReturn(null).when(mockBinaryMessenger).makeBackgroundTaskQueue();
    PackageManager mockPackageManager = mock(PackageManager.class);
    ProcessTextChannel processTextChannel =
        new ProcessTextChannel(mockDartExecutor, mockPackageManager);

    // Set up mocked result for PackageManager.queryIntentActivities.
    ResolveInfo action1 = createFakeResolveInfo("Action1", mockPackageManager);
    ResolveInfo action2 = createFakeResolveInfo("Action2", mockPackageManager);
    List<ResolveInfo> infos = new ArrayList<ResolveInfo>(Arrays.asList(action1, action2));
    when(mockPackageManager.queryIntentActivities(
            any(Intent.class), any(PackageManager.ResolveInfoFlags.class)))
        .thenReturn(infos);

    // ProcessTextPlugin should retrieve the mocked text actions.
    ProcessTextPlugin processTextPlugin = new ProcessTextPlugin(processTextChannel);
    Map<String, String> textActions = processTextPlugin.queryTextActions();
    final String action1Id = "mockActivityName.Action1";
    final String action2Id = "mockActivityName.Action2";
    assertEquals(textActions, Map.of(action1Id, "Action1", action2Id, "Action2"));

    // Set up the activity binding.
    ActivityPluginBinding mockActivityPluginBinding = mock(ActivityPluginBinding.class);
    Activity mockActivity = mock(Activity.class);
    when(mockActivityPluginBinding.getActivity()).thenReturn(mockActivity);
    processTextPlugin.onAttachedToActivity(mockActivityPluginBinding);

    // Execute the first action.
    String textToBeProcessed = "Flutter!";
    MethodChannel.Result result = mock(MethodChannel.Result.class);
    processTextPlugin.processTextAction(action1Id, textToBeProcessed, false, result);
    ShadowLooper.runUiThreadTasks();

    // Activity.startActivityForResult should have been called.
    ArgumentCaptor<Intent> intentCaptor = ArgumentCaptor.forClass(Intent.class);
    verify(mockActivity, times(1)).startActivityForResult(intentCaptor.capture(), anyInt());
    Intent intent = intentCaptor.getValue();
    assertEquals(textToBeProcessed, intent.getStringExtra(Intent.EXTRA_PROCESS_TEXT));

    // Simulate an Android activity answer which returns a transformed text.
    String processedText = "Flutter!!!";
    Intent resultIntent = new Intent();
    resultIntent.putExtra(Intent.EXTRA_PROCESS_TEXT, processedText);
    processTextPlugin.onActivityResult(result.hashCode(), Activity.RESULT_OK, resultIntent);

    // Success with the transformed text is expected.
    verify(result).success(processedText);
  }

  @Test
  public void doNotCrashOnNonRelatedActivityResult() {
    DartExecutor mockDartExecutor = mock(DartExecutor.class);
    BinaryMessenger mockBinaryMessenger = mock(BinaryMessenger.class);
    when(mockDartExecutor.getBinaryMessenger()).thenReturn(mockBinaryMessenger);
    doReturn(null).when(mockBinaryMessenger).makeBackgroundTaskQueue();
    PackageManager mockPackageManager = mock(PackageManager.class);
    ProcessTextChannel processTextChannel =
        new ProcessTextChannel(mockDartExecutor, mockPackageManager);

    // Set up mocked result for PackageManager.queryIntentActivities.
    ResolveInfo action1 = createFakeResolveInfo("Action1", mockPackageManager);
    ResolveInfo action2 = createFakeResolveInfo("Action2", mockPackageManager);
    List<ResolveInfo> infos = new ArrayList<ResolveInfo>(Arrays.asList(action1, action2));
    when(mockPackageManager.queryIntentActivities(
            any(Intent.class), any(PackageManager.ResolveInfoFlags.class)))
        .thenReturn(infos);

    // ProcessTextPlugin should retrieve the mocked text actions.
    ProcessTextPlugin processTextPlugin = new ProcessTextPlugin(processTextChannel);
    Map<String, String> textActions = processTextPlugin.queryTextActions();
    final String action1Id = "mockActivityName.Action1";
    final String action2Id = "mockActivityName.Action2";
    assertEquals(textActions, Map.of(action1Id, "Action1", action2Id, "Action2"));

    // Set up the activity binding.
    ActivityPluginBinding mockActivityPluginBinding = mock(ActivityPluginBinding.class);
    Activity mockActivity = mock(Activity.class);
    when(mockActivityPluginBinding.getActivity()).thenReturn(mockActivity);
    processTextPlugin.onAttachedToActivity(mockActivityPluginBinding);

    // Execute the first action.
    String textToBeProcessed = "Flutter!";
    MethodChannel.Result result = mock(MethodChannel.Result.class);
    processTextPlugin.processTextAction(action1Id, textToBeProcessed, false, result);
    ShadowLooper.runUiThreadTasks();

    // Activity.startActivityForResult should have been called.
    ArgumentCaptor<Intent> intentCaptor = ArgumentCaptor.forClass(Intent.class);
    verify(mockActivity, times(1)).startActivityForResult(intentCaptor.capture(), anyInt());
    Intent intent = intentCaptor.getValue();
    assertEquals(textToBeProcessed, intent.getStringExtra(Intent.EXTRA_PROCESS_TEXT));

    // Result to a request not sent by this plugin should be ignored.
    final int externalRequestCode = 42;
    processTextPlugin.onActivityResult(externalRequestCode, Activity.RESULT_OK, new Intent());

    // Simulate an Android activity answer which returns a transformed text.
    String processedText = "Flutter!!!";
    Intent resultIntent = new Intent();
    resultIntent.putExtra(Intent.EXTRA_PROCESS_TEXT, processedText);
    processTextPlugin.onActivityResult(result.hashCode(), Activity.RESULT_OK, resultIntent);

    // Success with the transformed text is expected.
    verify(result).success(processedText);
  }

  @Test
  public void failedLaunchWithIllegalStateExceptionCompletesOnceAndIgnoresLateCancellation() {
    TestFixture fixture = createChannelFixture("Action1");
    AtomicReference<Integer> capturedRequestCode = new AtomicReference<>();
    doAnswer(
            invocation -> {
              capturedRequestCode.set(invocation.getArgument(1));
              throw new IllegalStateException("Activity launch failed");
            })
        .when(fixture.mockActivity)
        .startActivityForResult(any(Intent.class), anyInt());

    OneShotResult result = new OneShotResult();
    ArrayList<Object> args = new ArrayList<>(Arrays.asList(fixture.actionId, "Flutter!", false));
    fixture.processTextChannel.parsingMethodHandler.onMethodCall(
        new MethodCall("ProcessText.processTextAction", args), result);
    ShadowLooper.runUiThreadTasks();

    assertNotNull(
        "Expected Activity.startActivityForResult to be invoked", capturedRequestCode.get());
    assertEquals("Failed launch should complete with exactly one error", 1, result.errorCount);
    assertEquals("Failed launch should not report success", 0, result.successCount);
    assertEquals("error", result.errorCode);
    assertNotNull(result.errorMessage);
    assertTrue(result.errorMessage.contains("Activity launch failed"));

    // If Android subsequently delivers a late cancellation for the failed launch's requestCode,
    // the plugin must ignore it rather than submitting a second reply to the one-shot Result.
    boolean handled =
        fixture.processTextPlugin.onActivityResult(
            capturedRequestCode.get(), Activity.RESULT_CANCELED, null);
    assertFalse("Late cancellation for a failed launch must be ignored", handled);
    assertEquals(1, result.errorCount);
    assertEquals(0, result.successCount);
  }

  @Test
  public void failedLaunchWithActivityNotFoundExceptionCompletesOnceAndIgnoresLateCancellation() {
    TestFixture fixture = createChannelFixture("Action1");
    AtomicReference<Integer> capturedRequestCode = new AtomicReference<>();
    doAnswer(
            invocation -> {
              capturedRequestCode.set(invocation.getArgument(1));
              throw new ActivityNotFoundException("No Activity found to handle Intent");
            })
        .when(fixture.mockActivity)
        .startActivityForResult(any(Intent.class), anyInt());

    OneShotResult result = new OneShotResult();
    ArrayList<Object> args = new ArrayList<>(Arrays.asList(fixture.actionId, "Flutter!", false));
    fixture.processTextChannel.parsingMethodHandler.onMethodCall(
        new MethodCall("ProcessText.processTextAction", args), result);
    ShadowLooper.runUiThreadTasks();

    assertNotNull(
        "Expected Activity.startActivityForResult to be invoked", capturedRequestCode.get());
    assertEquals("Failed launch should complete with exactly one error", 1, result.errorCount);
    assertEquals("Failed launch should not report success", 0, result.successCount);
    assertEquals("error", result.errorCode);
    assertNotNull(result.errorMessage);
    assertTrue(result.errorMessage.contains("No Activity found to handle Intent"));

    boolean handled =
        fixture.processTextPlugin.onActivityResult(
            capturedRequestCode.get(), Activity.RESULT_CANCELED, null);
    assertFalse("Late cancellation for a failed launch must be ignored", handled);
    assertEquals(1, result.errorCount);
    assertEquals(0, result.successCount);
  }

  @Test
  public void failedLaunchWithNullExceptionMessageCompletesOnceAndIgnoresLateCancellation() {
    TestFixture fixture = createChannelFixture("Action1");
    AtomicReference<Integer> capturedRequestCode = new AtomicReference<>();
    doAnswer(
            invocation -> {
              capturedRequestCode.set(invocation.getArgument(1));
              throw new IllegalStateException();
            })
        .when(fixture.mockActivity)
        .startActivityForResult(any(Intent.class), anyInt());

    OneShotResult result = new OneShotResult();
    ArrayList<Object> args = new ArrayList<>(Arrays.asList(fixture.actionId, "Flutter!", false));
    fixture.processTextChannel.parsingMethodHandler.onMethodCall(
        new MethodCall("ProcessText.processTextAction", args), result);
    ShadowLooper.runUiThreadTasks();

    assertNotNull(capturedRequestCode.get());
    assertEquals(1, result.errorCount);
    assertEquals(0, result.successCount);
    assertEquals("error", result.errorCode);
    assertNull(result.errorMessage);

    boolean handled =
        fixture.processTextPlugin.onActivityResult(
            capturedRequestCode.get(), Activity.RESULT_CANCELED, null);
    assertFalse("Late cancellation for a failed launch must be ignored", handled);
    assertEquals(1, result.errorCount);
    assertEquals(0, result.successCount);
  }

  @Test
  public void failedLaunchAfterReentrantActivityResultDoesNotReplyTwice() {
    TestFixture fixture = createChannelFixture("Action1");
    AtomicReference<Integer> capturedRequestCode = new AtomicReference<>();
    doAnswer(
            invocation -> {
              int requestCode = invocation.getArgument(1);
              capturedRequestCode.set(requestCode);
              fixture.processTextPlugin.onActivityResult(
                  requestCode, Activity.RESULT_CANCELED, null);
              throw new IllegalStateException("Post-result failure");
            })
        .when(fixture.mockActivity)
        .startActivityForResult(any(Intent.class), anyInt());

    OneShotResult result = new OneShotResult();
    ArrayList<Object> args = new ArrayList<>(Arrays.asList(fixture.actionId, "Flutter!", false));
    fixture.processTextChannel.parsingMethodHandler.onMethodCall(
        new MethodCall("ProcessText.processTextAction", args), result);
    ShadowLooper.runUiThreadTasks();

    assertNotNull(capturedRequestCode.get());
    assertEquals(1, result.successCount);
    assertEquals(0, result.errorCount);
    assertNull(result.successValue);
  }

  @Test
  public void ordinaryCancellationOfLaunchedActivityReturnsNull() {
    TestFixture fixture = createChannelFixture("Action1");
    AtomicReference<Integer> capturedRequestCode = new AtomicReference<>();
    doAnswer(
            invocation -> {
              capturedRequestCode.set(invocation.getArgument(1));
              return null;
            })
        .when(fixture.mockActivity)
        .startActivityForResult(any(Intent.class), anyInt());

    OneShotResult result = new OneShotResult();
    ArrayList<Object> args = new ArrayList<>(Arrays.asList(fixture.actionId, "Flutter!", false));
    fixture.processTextChannel.parsingMethodHandler.onMethodCall(
        new MethodCall("ProcessText.processTextAction", args), result);
    ShadowLooper.runUiThreadTasks();

    assertNotNull(capturedRequestCode.get());
    assertEquals(0, result.errorCount);
    assertEquals(0, result.successCount);

    boolean handled =
        fixture.processTextPlugin.onActivityResult(
            capturedRequestCode.get(), Activity.RESULT_CANCELED, null);
    assertTrue(handled);
    assertEquals(1, result.successCount);
    assertEquals(0, result.errorCount);
    assertNull(result.successValue);
  }

  @Test
  public void successfulTransformOfLaunchedActivityReturnsProcessedText() {
    TestFixture fixture = createChannelFixture("Action1");
    AtomicReference<Integer> capturedRequestCode = new AtomicReference<>();
    doAnswer(
            invocation -> {
              capturedRequestCode.set(invocation.getArgument(1));
              return null;
            })
        .when(fixture.mockActivity)
        .startActivityForResult(any(Intent.class), anyInt());

    OneShotResult result = new OneShotResult();
    ArrayList<Object> args = new ArrayList<>(Arrays.asList(fixture.actionId, "Flutter!", false));
    fixture.processTextChannel.parsingMethodHandler.onMethodCall(
        new MethodCall("ProcessText.processTextAction", args), result);
    ShadowLooper.runUiThreadTasks();

    assertNotNull(capturedRequestCode.get());
    Intent data = new Intent();
    data.putExtra(Intent.EXTRA_PROCESS_TEXT, "Flutter!!!");

    boolean handled =
        fixture.processTextPlugin.onActivityResult(
            capturedRequestCode.get(), Activity.RESULT_OK, data);
    assertTrue(handled);
    assertEquals(1, result.successCount);
    assertEquals(0, result.errorCount);
    assertEquals("Flutter!!!", result.successValue);
  }

  private TestFixture createChannelFixture(String actionLabel) {
    DartExecutor mockDartExecutor = mock(DartExecutor.class);
    BinaryMessenger mockBinaryMessenger = mock(BinaryMessenger.class);
    when(mockDartExecutor.getBinaryMessenger()).thenReturn(mockBinaryMessenger);
    doReturn(null).when(mockBinaryMessenger).makeBackgroundTaskQueue();

    PackageManager mockPackageManager = mock(PackageManager.class);
    ResolveInfo action = createFakeResolveInfo(actionLabel, mockPackageManager);
    List<ResolveInfo> infos = Collections.singletonList(action);
    when(mockPackageManager.queryIntentActivities(
            any(Intent.class), any(PackageManager.ResolveInfoFlags.class)))
        .thenReturn(infos);

    ProcessTextChannel processTextChannel =
        new ProcessTextChannel(mockDartExecutor, mockPackageManager);
    ProcessTextPlugin processTextPlugin = new ProcessTextPlugin(processTextChannel);

    OneShotResult queryResult = new OneShotResult();
    processTextChannel.parsingMethodHandler.onMethodCall(
        new MethodCall("ProcessText.queryTextActions", null), queryResult);
    assertEquals(1, queryResult.successCount);
    assertEquals(0, queryResult.errorCount);

    ActivityPluginBinding mockActivityBinding = mock(ActivityPluginBinding.class);
    Activity mockActivity = mock(Activity.class);
    when(mockActivityBinding.getActivity()).thenReturn(mockActivity);
    processTextPlugin.onAttachedToActivity(mockActivityBinding);

    return new TestFixture(
        "mockActivityName." + actionLabel, mockActivity, processTextChannel, processTextPlugin);
  }

  private static final class TestFixture {
    final String actionId;
    final Activity mockActivity;
    final ProcessTextChannel processTextChannel;
    final ProcessTextPlugin processTextPlugin;

    TestFixture(
        String actionId,
        Activity mockActivity,
        ProcessTextChannel processTextChannel,
        ProcessTextPlugin processTextPlugin) {
      this.actionId = actionId;
      this.mockActivity = mockActivity;
      this.processTextChannel = processTextChannel;
      this.processTextPlugin = processTextPlugin;
    }
  }

  /**
   * One-shot {@link MethodChannel.Result} matching {@code DartMessenger.Reply}'s single-reply
   * contract: a second reply throws {@code IllegalStateException("Reply already submitted")}.
   */
  private static final class OneShotResult implements MethodChannel.Result {
    private final AtomicBoolean replied = new AtomicBoolean(false);
    int successCount = 0;
    int errorCount = 0;
    @Nullable Object successValue;
    @Nullable String errorCode;
    @Nullable String errorMessage;

    private void claimReply() {
      if (replied.getAndSet(true)) {
        throw new IllegalStateException("Reply already submitted");
      }
    }

    @Override
    public void success(@Nullable Object result) {
      claimReply();
      successCount++;
      successValue = result;
    }

    @Override
    public void error(
        @NonNull String errorCode, @Nullable String errorMessage, @Nullable Object errorDetails) {
      claimReply();
      errorCount++;
      this.errorCode = errorCode;
      this.errorMessage = errorMessage;
    }

    @Override
    public void notImplemented() {
      claimReply();
    }
  }

  private ResolveInfo createFakeResolveInfo(String label, PackageManager mockPackageManager) {
    ResolveInfo resolveInfo = mock(ResolveInfo.class);
    ActivityInfo activityInfo = new ActivityInfo();
    when(resolveInfo.loadLabel(mockPackageManager)).thenReturn(label);

    // Use Java reflection to set required member variables.
    try {
      Field activityField = ResolveInfo.class.getDeclaredField("activityInfo");
      activityField.setAccessible(true);
      activityField.set(resolveInfo, activityInfo);
      Field packageNameField = PackageItemInfo.class.getDeclaredField("packageName");
      packageNameField.setAccessible(true);
      packageNameField.set(activityInfo, "mockActivityPackageName");
      Field nameField = PackageItemInfo.class.getDeclaredField("name");
      nameField.setAccessible(true);
      nameField.set(activityInfo, "mockActivityName." + label);
    } catch (Exception ex) {
      // Test will failed if reflection APIs throw.
    }

    return resolveInfo;
  }
}
