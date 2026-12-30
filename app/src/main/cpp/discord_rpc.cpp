#define DISCORDPP_IMPLEMENTATION
#include <discordpp.h>

#include <jni.h>
#include <cstdint>
#include <memory>
#include <mutex>
#include <optional>
#include <string>
#include <utility>

namespace {
std::unique_ptr<discordpp::Client> client;
std::mutex clientMutex;

std::string fromJava(JNIEnv* env, jstring value) {
    if (value == nullptr) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

std::optional<std::string> optionalString(const std::string& value) {
    if (value.empty()) return std::nullopt;
    return value;
}
}  // namespace

extern "C" JNIEXPORT void JNICALL
Java_org_koitharu_kotatsu_scrobbling_discord_ui_DiscordSocialRpc_nativeInit(
    JNIEnv*, jobject, jlong applicationId
) {
    std::lock_guard<std::mutex> lock(clientMutex);
    if (!client) {
        client = std::make_unique<discordpp::Client>();
        client->SetApplicationId(static_cast<uint64_t>(applicationId));
    }
}

extern "C" JNIEXPORT void JNICALL
Java_org_koitharu_kotatsu_scrobbling_discord_ui_DiscordSocialRpc_nativeUpdate(
    JNIEnv* env,
    jobject,
    jstring nameValue,
    jstring detailsValue,
    jstring stateValue,
    jstring largeImageValue,
    jstring largeTextValue,
    jstring smallImageValue,
    jstring smallTextValue,
    jlong startTimestamp,
    jstring firstButtonLabelValue,
    jstring firstButtonUrlValue,
    jstring secondButtonLabelValue,
    jstring secondButtonUrlValue
) {
    std::lock_guard<std::mutex> lock(clientMutex);
    if (!client) return;

    discordpp::Activity activity;
    activity.SetName(fromJava(env, nameValue));
    activity.SetType(discordpp::ActivityTypes::Watching);
    activity.SetDetails(optionalString(fromJava(env, detailsValue)));
    activity.SetState(optionalString(fromJava(env, stateValue)));

    discordpp::ActivityAssets assets;
    assets.SetLargeImage(optionalString(fromJava(env, largeImageValue)));
    assets.SetLargeText(optionalString(fromJava(env, largeTextValue)));
    assets.SetSmallImage(optionalString(fromJava(env, smallImageValue)));
    assets.SetSmallText(optionalString(fromJava(env, smallTextValue)));
    activity.SetAssets(assets);

    if (startTimestamp > 0) {
        discordpp::ActivityTimestamps timestamps;
        timestamps.SetStart(static_cast<uint64_t>(startTimestamp / 1000));
        activity.SetTimestamps(timestamps);
    }

    const auto addButton = [&](jstring labelValue, jstring urlValue) {
        const std::string label = fromJava(env, labelValue);
        const std::string url = fromJava(env, urlValue);
        if (!label.empty() && !url.empty()) {
            discordpp::ActivityButton button;
            button.SetLabel(label);
            button.SetUrl(url);
            activity.AddButton(std::move(button));
        }
    };
    addButton(firstButtonLabelValue, firstButtonUrlValue);
    addButton(secondButtonLabelValue, secondButtonUrlValue);

    client->UpdateRichPresence(std::move(activity), [](discordpp::ClientResult) {});
}

extern "C" JNIEXPORT void JNICALL
Java_org_koitharu_kotatsu_scrobbling_discord_ui_DiscordSocialRpc_nativeClear(
    JNIEnv*, jobject
) {
    std::lock_guard<std::mutex> lock(clientMutex);
    if (client) client->ClearRichPresence();
}

extern "C" JNIEXPORT void JNICALL
Java_org_koitharu_kotatsu_scrobbling_discord_ui_DiscordSocialRpc_nativeRunCallbacks(
    JNIEnv*, jobject
) {
    std::lock_guard<std::mutex> lock(clientMutex);
    if (client) discordpp::RunCallbacks();
}
