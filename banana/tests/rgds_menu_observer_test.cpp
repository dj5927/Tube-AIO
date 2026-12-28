#include "../native/rgds_menu_observer.hpp"
#include <cassert>
#include <fstream>
#include <iostream>
int main() {
 tube::FrontendMenuState state;state.feed("bananafront: [menu] op");assert(!state.open);state.feed("en\n");assert(state.open);state.feed("something [menu] closed\n");assert(state.open);state.feed("bananafront: [menu] closed\n");assert(!state.open);
 char d[]="/tmp/tube-menu-unit-XXXXXX";assert(mkdtemp(d));std::string p=std::string(d)+"/bananafront.log";
 {std::ofstream f(p);f<<"bananafront: [menu] open\n";}tube::FrontendMenuLog log(p.c_str());assert(!log.menuOpen());
 assert(!rename(p.c_str(),(p+".old").c_str()));{std::ofstream f(p);f<<"bananafront: [menu] open\n";}assert(log.menuOpen());{std::ofstream f(p,std::ios::app);f<<"bananafront: [menu] closed\n";}assert(!log.menuOpen());
 unlink(p.c_str());unlink((p+".old").c_str());rmdir(d);std::cout<<"RGDS_MENU_OBSERVER_OK\n";
}
