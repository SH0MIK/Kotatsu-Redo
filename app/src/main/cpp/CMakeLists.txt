cmake_minimum_required(VERSION 3.22.1)
project(kotatsu_discord_rpc)

find_package(discord_partner_sdk REQUIRED CONFIG)

add_library(kotatsu_discord_rpc SHARED discord_rpc.cpp)
target_compile_features(kotatsu_discord_rpc PRIVATE cxx_std_20)
target_compile_options(kotatsu_discord_rpc PRIVATE -Wall -Wextra)
target_link_libraries(
    kotatsu_discord_rpc
    PRIVATE
    discord_partner_sdk::discord_partner_sdk
    android
    log
)
