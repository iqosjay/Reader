cmake_minimum_required(VERSION 3.22.1)
project(reader LANGUAGES C CXX)

# All Reader native features belong to this one shared target.
add_library(reader SHARED
  event/channel.cpp
  event/epoll.cpp
  event/event_looper.cpp
  transfer/http_request.cpp
  transfer/transfer_server.cpp
  transfer/transfer_jni.cpp
  sqlite_jni.cpp
  third_party/sqlite/sqlite3.c
)
target_compile_features(reader PRIVATE cxx_std_17)
target_include_directories(reader PRIVATE third_party/sqlite)
target_compile_definitions(reader PRIVATE
  SQLITE_THREADSAFE=1
  SQLITE_OMIT_LOAD_EXTENSION=1
  SQLITE_DEFAULT_FOREIGN_KEYS=1
  SQLITE_DQS=0
)
set_target_properties(reader PROPERTIES C_VISIBILITY_PRESET hidden CXX_VISIBILITY_PRESET hidden)
target_link_libraries(reader PRIVATE android m)
