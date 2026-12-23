cmake_minimum_required(VERSION 3.20)
project(TalentMatchDesktop VERSION 1.2.0 LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_AUTOMOC ON)

find_package(Qt6 REQUIRED COMPONENTS Core Gui Qml Quick Network)

qt_standard_project_setup(REQUIRES 6.5)

qt_add_executable(talentmatch-desktop
    src/main.cpp
)

qt_add_qml_module(talentmatch-desktop
    URI TalentMatch
    VERSION 1.0
    QML_FILES
        qml/Main.qml
)

set_target_properties(talentmatch-desktop PROPERTIES
    MACOSX_BUNDLE TRUE
    WIN32_EXECUTABLE TRUE
)

target_link_libraries(talentmatch-desktop PRIVATE
    Qt6::Core
    Qt6::Gui
    Qt6::Qml
    Qt6::Quick
    Qt6::Network
)
