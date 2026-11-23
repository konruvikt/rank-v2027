package ru.fsork.dto;

/**
 * Возрастная группа участника: мужская (M) или женская (W) с указанным возрастом.
 */
public enum AgeGroup {
  M10(Gender.MALE, 10),
  M12(Gender.MALE, 12),
  M14(Gender.MALE, 14),
  M16(Gender.MALE, 16),
  M18(Gender.MALE, 18),
  M20(Gender.MALE, 20),
  M21(Gender.MALE, 21),
  M21A(Gender.MALE, 21),
  M35(Gender.MALE, 35),
  M40(Gender.MALE, 40),
  M45(Gender.MALE, 45),
  M50(Gender.MALE, 50),
  M55(Gender.MALE, 55),
  M60(Gender.MALE, 60),
  M65(Gender.MALE, 65),
  M70(Gender.MALE, 70),
  M75(Gender.MALE, 75),
  M80(Gender.MALE, 80),
  W10(Gender.FEMALE, 10),
  W12(Gender.FEMALE, 12),
  W14(Gender.FEMALE, 14),
  W16(Gender.FEMALE, 16),
  W18(Gender.FEMALE, 18),
  W20(Gender.FEMALE, 20),
  W21(Gender.FEMALE, 21),
  W21A(Gender.FEMALE, 21),
  W35(Gender.FEMALE, 35),
  W40(Gender.FEMALE, 40),
  W45(Gender.FEMALE, 45),
  W50(Gender.FEMALE, 50),
  W55(Gender.FEMALE, 55),
  W60(Gender.FEMALE, 60),
  W65(Gender.FEMALE, 65),
  W70(Gender.FEMALE, 70),
  W75(Gender.FEMALE, 75),
  W80(Gender.FEMALE, 80);

  private final Gender gender;
  private final int age;

  AgeGroup(Gender gender, int age) {
    this.gender = gender;
    this.age = age;
  }

  public Gender gender() {
    return gender;
  }

  public int age() {
    return age;
  }

  /**
   * Ключ строки в таблице «Ранг возрастной группы» (application.yml). Для Ж21А и М21А это «21A», для остальных групп — возраст.
   */
  public String ageGroupRankKey() {
    return isSpecialTwentyOneA() ? "21A" : String.valueOf(age);
  }

  /**
   * Особые группы 21А (Ж21А, М21А): ранг берётся только из таблицы, Rсор не рассчитывается.
   */
  public boolean isSpecialTwentyOneA() {
    return this == W21A || this == M21A;
  }
}
