package com.arenaops.service;

import com.arenaops.dto.ChangePasswordDTO;
import com.arenaops.dto.LoginDTO;
import com.arenaops.dto.ProfileDTO;
import com.arenaops.dto.RegisterDTO;
import com.arenaops.vo.UserVO;

public interface AuthService {

    UserVO register(RegisterDTO dto);

    UserVO login(LoginDTO dto);

    UserVO current();

    void updateProfile(ProfileDTO dto);

    void changePassword(ChangePasswordDTO dto);
}
